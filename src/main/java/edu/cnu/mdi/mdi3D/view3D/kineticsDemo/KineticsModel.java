package edu.cnu.mdi.mdi3D.view3D.kineticsDemo;


import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A physics model of an ideal gas: non-interacting particles in a 3D box that
 * collide elastically with the box's walls.
 * <p>
 * The model maintains an internal mutable state (positions + velocities) and
 * exposes a UI-friendly {@link SimulationSnapshot} containing a packed
 * {@code float[]} copy of the positions.
 * </p>
 *
 * <h2>Double buffering (front/back) and published snapshots</h2>
 * <ul>
 *   <li>The simulation thread writes new positions into the <em>back</em> buffer.</li>
 *   <li>After the update, buffers are swapped so the <em>front</em> buffer is always
 *       the most recently completed frame.</li>
 *   <li>The working buffers are never handed to the display. Each update then
 *       publishes an immutable snapshot holding its own copy of the front
 *       buffer, so a consumer may keep a snapshot while the simulation runs on.</li>
 *   <li>{@link #getSnapshot()} is <b>side-effect free</b> and returns the most
 *       recently published snapshot.</li>
 * </ul>
 */
public class KineticsModel {
	// This is the complete internal state of the simulation, including velocities.
	// The public snapshot only exposes positions (raw coords), which is all the GUI needs.

	private final List<PhysicsParticle> internalState = new ArrayList<>();

	// Side length of the bounding cube used by update()'s elastic walls and by
	// computeEntropy()'s occupancy histogram. Reassigned (not just read) by
	// reset(), which is why this cannot be final.
	private float length;

	// Double buffers for coordinates (packed x,y,z). Reallocated by reset()
	// when the particle count changes, which is why these cannot be final.
	// Neither reset() nor update() is synchronized against the other; callers
	// must not call reset() concurrently with update() on another thread.
	private float[] bufferA;
	private float[] bufferB;
	private volatile float[] frontBuffer;
	private volatile float[] backBuffer;
	
	// Stable presentation state, never backed by a working buffer.
	private volatile SimulationSnapshot<Particle> publishedSnapshot;

	private float temperature;
	private float time = 0f;
	private float timeStep = 0.0083f; // ~120 updates per second

	// Cached entropy computed on the simulation thread.
	private volatile float lastEntropy = 0f;

	// Optional rate-limit for entropy computation (compute every N updates)
	private int entropyEvery = 1;
	private int entropyCounter = 0;

	/**
	 * Initializes the simulation.
	 *
	 * @param count          number of particles
	 * @param length         side length of the bounding cube
	 * @param volumeFraction fraction of the side {@code length} defining the
	 *                       initial corner sub-cube (e.g. 0.25, which fills
	 *                       0.25<sup>3</sup> = 1/64 of the box's volume)
	 * @param initialTemp    initial "temperature" (sets RMS speed; sigma = sqrt(T))
	 */
	public KineticsModel(int count, float length, float volumeFraction, float initialTemp) {
		this.temperature = initialTemp;
		this.length = length;
		this.bufferA = new float[count * 3];
		this.bufferB = new float[count * 3];
		this.frontBuffer = bufferA;
		this.backBuffer = bufferB;

		Random rnd = new Random();

		// Initialize particles in a sub-cube to create a low-entropy starting state.
		float subBound = length * volumeFraction;

		// In sim units, sigma = sqrt(T)
		float sigma = (float) Math.sqrt(temperature);

		for (int i = 0; i < count; i++) {
			float px = rnd.nextFloat() * subBound;
			float py = rnd.nextFloat() * subBound;
			float pz = rnd.nextFloat() * subBound;

			// Gaussian velocities create a Maxwell-Boltzmann distribution
			float vx = (float) (rnd.nextGaussian() * sigma);
			float vy = (float) (rnd.nextGaussian() * sigma);
			float vz = (float) (rnd.nextGaussian() * sigma);

			internalState.add(new PhysicsParticle(px, py, pz, vx, vy, vz));
		}

		// Seed the front buffer and publish the initial state.
		initializeFrontBuffer();
		lastEntropy = computeEntropy();
		publishSnapshot();
	}

	/**
	 * Returns the number of particles.
	 *
	 * @return particle count
	 */
	public int size() {
		return internalState.size();
	}

	/**
	 * Set the simulation time step.
	 *
	 * @param dt time step (seconds in simulation units)
	 */
	public void setTimeStep(float dt) {
		if (dt > 0) {
			this.timeStep = dt;
		}
	}

	/**
	 * Optional rate-limit for entropy computation.
	 *
	 * @param every compute entropy every N updates (>=1)
	 */
	public void setEntropyEvery(int every) {
		this.entropyEvery = Math.max(1, every);
	}

	// Populate the initial coordinate buffer from the internal state.
	private void initializeFrontBuffer() {
		for (int i = 0; i < internalState.size(); i++) {
			PhysicsParticle p = internalState.get(i);
			frontBuffer[3 * i] = p.x;
			frontBuffer[3 * i + 1] = p.y;
			frontBuffer[3 * i + 2] = p.z;
		}
	}

	/**
	 * Advance the simulation by one step.
	 * <p>
	 * This method is intended to run on the simulation thread.
	 * </p>
	 */
	public void update() {
		// Write into backBuffer
		final float[] out = backBuffer;

		for (int i = 0; i < internalState.size(); i++) {
			PhysicsParticle p = internalState.get(i);
			p.move(timeStep, length);

			out[3 * i] = p.x;
			out[3 * i + 1] = p.y;
			out[3 * i + 2] = p.z;
		}

		time += timeStep;

		// Entropy (optionally rate-limited)
		entropyCounter++;
		if (entropyCounter >= entropyEvery) {
			lastEntropy = computeEntropy();
			entropyCounter = 0;
		}

		// Complete the working-buffer update.
		swapBuffers();

		// Publish an independent, stable presentation snapshot.
		publishSnapshot();
	}

	// Single point of truth for swapping buffers.
	private void swapBuffers() {
		final float[] oldFront = frontBuffer;
		frontBuffer = backBuffer;
		backBuffer = oldFront;
	}
	
	/**
	 * Publish a stable snapshot of the completed simulation state.
	 *
	 * Called only from the simulation thread, or during initialization
	 * before the model is made available to other threads.
	 *
	 * The coordinate array is independent of both working buffers.
	 */
	private void publishSnapshot() {
	    publishedSnapshot = new SimulationSnapshot<>(
	            null,
	            frontBuffer.clone(),
	            time,
	            lastEntropy);
	}

	/**
	 * Returns the most recently published simulation snapshot.
	 *
	 * The coordinate array is independent of the simulation's
	 * working buffers and will not be modified by the model.
	 * Consumers must treat the returned coordinates as read-only.
	 *
	 * Safe to call from the EDT.
	 *
	 * @return the latest stable simulation snapshot
	 */
	public SimulationSnapshot<Particle> getSnapshot() {
	    return publishedSnapshot;
	}
	
	/**
	 * Computes the Shannon entropy of the system based on a coarse 3D occupancy histogram.
	 * <p>
	 * This is O(N) in the number of particles and is intended to run on the simulation thread.
	 * </p>
	 *
	 * @return entropy in nats
	 */
	public float computeEntropy() {
		int[][][] histogram = new int[10][10][10];
		for (PhysicsParticle p : internalState) {
			int hx = Math.min((int) (p.x / (length / 10f)), 9);
			int hy = Math.min((int) (p.y / (length / 10f)), 9);
			int hz = Math.min((int) (p.z / (length / 10f)), 9);
			histogram[hx][hy][hz]++;
		}

		double entropy = 0.0;
		int totalParticles = internalState.size();
		for (int x = 0; x < 10; x++) {
			for (int y = 0; y < 10; y++) {
				for (int z = 0; z < 10; z++) {
					int count = histogram[x][y][z];
					if (count > 0) {
						double p = (double) count / totalParticles;
						entropy -= p * Math.log(p);
					}
				}
			}
		}
		return (float) entropy;
	}

	/**
	 * Adjust the temperature (scales particle velocities).
	 *
	 * @param newTemp new temperature (>0)
	 */
	public void setTemperature(float newTemp) {
		if (newTemp <= 0) {
			return;
		}
		float oldSigma = (float) Math.sqrt(this.temperature);
		this.temperature = newTemp;
		float newSigma = (float) Math.sqrt(this.temperature);
		float ratio = newSigma / oldSigma;

		for (PhysicsParticle p : internalState) {
			p.vx *= ratio;
			p.vy *= ratio;
			p.vz *= ratio;
		}
	}

	/**
	 * Internal mutable class for physics calculations.
	 * Keeps velocity out of the public snapshot.
	 */
	private static class PhysicsParticle {
		float x, y, z;
		float vx, vy, vz;

		PhysicsParticle(float x, float y, float z, float vx, float vy, float vz) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.vx = vx;
			this.vy = vy;
			this.vz = vz;
		}

		void move(float dt, float dmax) {
			// Update position
			x += vx * dt;
			y += vy * dt;
			z += vz * dt;

			// Elastic collisions with walls (reverse velocity component)
			if (x < 0 || x > dmax) {
				vx *= -1;
				x = Math.max(0, Math.min(dmax, x));
			}
			if (y < 0 || y > dmax) {
				vy *= -1;
				y = Math.max(0, Math.min(dmax, y));
			}
			if (z < 0 || z > dmax) {
				vz *= -1;
				z = Math.max(0, Math.min(dmax, z));
			}
		}
	}

	/**
	 * Reinitialize the simulation with a new particle count and starting
	 * conditions, discarding any in-progress state.
	 * <p>
	 * Particles are placed at random positions within a cubic sub-region of
	 * side {@code length * volumeFraction} (so the gas starts confined to one
	 * corner of the box) and given Maxwell&ndash;Boltzmann-distributed
	 * velocities corresponding to {@code initialTemp}.
	 * </p>
	 * <p>
	 * Unlike the constructor, {@code count} and {@code length} here need not
	 * match the values originally passed to the constructor: the coordinate
	 * buffers are reallocated to the new {@code count}, and the new
	 * {@code length} becomes the elastic-wall bounding box used by
	 * {@link #update()} and the occupancy histogram used by
	 * {@link #computeEntropy()}, exactly as if a new {@code KineticsModel} had
	 * been constructed.
	 * </p>
	 * <p>
	 * Must not be called concurrently with {@link #update()} from another
	 * thread; neither method synchronizes against the other.
	 * </p>
	 *
	 * @param count           number of particles to create
	 * @param length          new side length of the bounding cube, used both
	 *                        for the initial confined sub-region and as the
	 *                        elastic-wall box for subsequent updates
	 * @param volumeFraction  fraction of {@code length} defining the initial
	 *                        confined sub-region, in {@code (0, 1]}
	 * @param initialTemp     initial temperature, used to set the standard
	 *                        deviation of the initial velocity distribution
	 */
	public void reset(int count, float length, float volumeFraction, float initialTemp) {
		internalState.clear();
		this.temperature = initialTemp;
		this.time = 0f;
		this.length = length;
		this.bufferA = new float[count * 3];
		this.bufferB = new float[count * 3];
		this.frontBuffer = bufferA;
		this.backBuffer = bufferB;

		Random rnd = new Random();
		float subBound = length * volumeFraction;
		float sigma = (float) Math.sqrt(temperature);

		for (int i = 0; i < count; i++) {
			float px = rnd.nextFloat() * subBound;
			float py = rnd.nextFloat() * subBound;
			float pz = rnd.nextFloat() * subBound;

			float vx = (float) (rnd.nextGaussian() * sigma);
			float vy = (float) (rnd.nextGaussian() * sigma);
			float vz = (float) (rnd.nextGaussian() * sigma);

			internalState.add(new PhysicsParticle(px, py, pz, vx, vy, vz));
		}

		initializeFrontBuffer();
		lastEntropy = computeEntropy();
		entropyCounter = 0;
		publishSnapshot();
	}

}
