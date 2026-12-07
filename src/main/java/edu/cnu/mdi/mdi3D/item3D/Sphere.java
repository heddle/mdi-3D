package edu.cnu.mdi.mdi3D.item3D;

import java.awt.Color;

import com.jogamp.opengl.GL;
import com.jogamp.opengl.GL2;
import com.jogamp.opengl.GLAutoDrawable;

import edu.cnu.mdi.mdi3D.panel.Panel3D;
import edu.cnu.mdi.mdi3D.panel.Support3D;

/**
 * A solid sphere, optionally with drawn latitude/longitude gridlines and
 * optional Phong-style lighting.
 */
public class Sphere extends Item3D {

	private float _radius;
	private float _x;
	private float _y;
	private float _z;
	private int _slices = 32; // Default resolution
	private int _stacks = 24; // Default resolution
	private float[] _theta; // Polar angles [0, π]
	private float[] _phi; // Azimuthal angles [-π, π]
	private Color _gridColor = Color.BLACK; // Default gridline color
	private boolean _lighted = false; // Phong lighting off by default (preserves prior visuals)

	/**
	 * Constructor for a Sphere item in 3D space.
	 *
	 * @param panel3D The parent 3D panel
	 * @param x       X coordinate of the center
	 * @param y       Y coordinate of the center
	 * @param z       Z coordinate of the center
	 * @param radius  Radius of the sphere
	 * @param color   Color of the sphere
	 */
	public Sphere(Panel3D panel3D, float x, float y, float z, float radius, Color color) {
		super(panel3D);
		setCenter(x, y, z);
		_radius = radius;
		// Store the color as the standard FILLCOLOR/FILLALPHA properties so
		// its alpha decides the render pass (see Panel3D) and so that
		// setFillColor/setFillAlpha (e.g. from AlphaSlider) take effect.
		if (color != null) {
			setFillColor(color);
		}
	}

	/**
	 * Set the center of the sphere.
	 *
	 * @param x X coordinate
	 * @param y Y coordinate
	 * @param z Z coordinate
	 */
	public void setCenter(float x, float y, float z) {
		_x = x;
		_y = y;
		_z = z;
	}

	/**
	 * Set the resolution of the sphere. Higher values for slices and stacks result
	 * in a smoother sphere.
	 *
	 * @param slices Number of slices (longitude divisions)
	 * @param stacks Number of stacks (latitude divisions)
	 */
	public void setResolution(int slices, int stacks) {
		_slices = Math.max(3, slices); // Ensure valid values
		_stacks = Math.max(2, stacks);
	}

	/**
	 * Set the gridlines for the sphere.
	 *
	 * @param theta Array of polar angles [0, π]
	 * @param phi   Array of azimuthal angles [-π, π]
	 */
	public void setGridlines(float[] theta, float[] phi) {
		_theta = theta;
		_phi = phi;
	}

	/**
	 * Set the color of the gridlines.
	 *
	 * @param gridColor The gridline color
	 */
	public void setGridColor(Color gridColor) {
		_gridColor = gridColor;
	}

	/**
	 * Enable or disable Phong-style lighting for this sphere.
	 *
	 * <p>When enabled, the sphere is drawn via
	 * {@link Support3D#solidShadedSphere(GLAutoDrawable, float, float, float,
	 * float, int, int, Color, boolean)} with a fixed directional light, so its
	 * shading visibly changes as the sphere (or the scene around it) rotates.
	 * Disabled by default, matching the flat-colour appearance existing callers
	 * already expect.
	 *
	 * @param lighted {@code true} to enable lighting; {@code false} for flat colour
	 */
	public void setLighted(boolean lighted) {
		_lighted = lighted;
	}

	/**
	 * Whether Phong-style lighting is enabled for this sphere.
	 *
	 * @return {@code true} if lighting is enabled
	 */
	public boolean isLighted() {
		return _lighted;
	}

	@Override
	public void draw(GLAutoDrawable drawable) {
		boolean grid = (_theta != null || _phi != null);
		GL2 gl = drawable.getGL().getGL2();

		// With gridlines, push the filled surface slightly back in depth.
		// Polygon offset only affects filled polygons, so it must be applied
		// to the sphere itself; applying it while drawing the lines (as an
		// earlier version did) has no effect at all.
		if (grid) {
			gl.glEnable(GL.GL_POLYGON_OFFSET_FILL);
			gl.glPolygonOffset(1.0f, 1.0f);
		}
		try {
			if (_lighted) {
				Support3D.solidShadedSphere(drawable, _x, _y, _z, _radius, _slices, _stacks, getFillColor(), true);
			} else {
				Support3D.solidSphere(drawable, _x, _y, _z, _radius, _slices, _stacks, getFillColor());
			}
		} finally {
			if (grid) {
				gl.glDisable(GL.GL_POLYGON_OFFSET_FILL);
			}
		}

		if (grid) {
			drawGridlines(drawable);
		}
	}

	/**
	 * Draws the gridlines on the sphere based on provided theta and phi values.
	 * Ensures hidden lines are not drawn.
	 */
	private void drawGridlines(GLAutoDrawable drawable) {
		GL2 gl = drawable.getGL().getGL2();

		// Enable depth testing to hide hidden parts of gridlines
		gl.glEnable(GL.GL_DEPTH_TEST);

		if (_theta != null) {
			drawThetaLines(drawable);
		}
		if (_phi != null) {
			drawPhiLines(drawable);
		}
	}

	/**
	 * Radius at which to draw a gridline sampled every {@code step} radians.
	 * <p>
	 * A straight segment between two points on the sphere dips inside it, by
	 * up to {@code r (1 - cos(step / 2))} at its midpoint, and would be partly
	 * hidden by the surface. Drawing the samples at {@code r / cos(step / 2)}
	 * keeps every segment on or just above the surface.
	 * </p>
	 */
	private float liftedRadius(double step) {
		return (float) (_radius / Math.cos(0.5 * step));
	}

	/**
	 * Draws meridian (longitude) lines at the given azimuthal angles (phi).
	 */
	private void drawPhiLines(GLAutoDrawable drawable) {
		final float r = liftedRadius(Math.PI / _slices);
		for (float phi : _phi) {
			float[] coords = new float[(_slices + 1) * 3];

			for (int i = 0; i <= _slices; i++) {
				float theta = (float) (Math.PI * i / _slices);
				float x = _x + r * (float) (Math.sin(theta) * Math.cos(phi));
				float y = _y + r * (float) (Math.sin(theta) * Math.sin(phi));
				float z = _z + r * (float) Math.cos(theta);

				coords[3 * i] = x;
				coords[3 * i + 1] = y;
				coords[3 * i + 2] = z;
			}

			Support3D.drawPolyLine(drawable, coords, _gridColor, 1.5f);
		}
	}

	/**
	 * Draws parallel (latitude) lines at the given polar angles (theta).
	 */
	private void drawThetaLines(GLAutoDrawable drawable) {
		final float r = liftedRadius(2.0 * Math.PI / _stacks);
		for (float theta : _theta) {

			// We want (_stacks + 1) samples around the circle, plus 1 extra to close the
			// loop.
			final int n = _stacks + 1;
			float[] coords = new float[(n + 1) * 3];

			for (int i = 0; i < n; i++) {
				float phi = (float) (-Math.PI + 2.0 * Math.PI * i / _stacks);

				float x = _x + r * (float) (Math.sin(theta) * Math.cos(phi));
				float y = _y + r * (float) (Math.sin(theta) * Math.sin(phi));
				float z = _z + r * (float) (Math.cos(theta));

				coords[3 * i] = x;
				coords[3 * i + 1] = y;
				coords[3 * i + 2] = z;
			}

			// Close loop: last point == first point
			coords[3 * n] = coords[0];
			coords[3 * n + 1] = coords[1];
			coords[3 * n + 2] = coords[2];

			Support3D.drawPolyLine(drawable, coords, _gridColor, 1.5f);
		}
	}

	@Override
	public float[] getSortPoint() {
		return new float[] { _x, _y, _z };
	}

}
