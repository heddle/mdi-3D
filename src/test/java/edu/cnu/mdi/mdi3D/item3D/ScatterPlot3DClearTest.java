package edu.cnu.mdi.mdi3D.item3D;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

/**
 * Points added after {@link ScatterPlot3D#clear} must survive that clear,
 * whatever thread called it and however the EDT interleaves its work.
 * No OpenGL is needed: the scatter plot is built without a panel, and the
 * private drain step that draw() runs each frame is invoked directly.
 */
class ScatterPlot3DClearTest {

	private static void drain(ScatterPlot3D sp) throws Exception {
		Method m = ScatterPlot3D.class.getDeclaredMethod("drainPending");
		m.setAccessible(true);
		m.invoke(sp);
	}

	private static void flushEdt() throws Exception {
		SwingUtilities.invokeAndWait(() -> { });
	}

	@Test
	void pointsAddedAfterAnOffEdtClearSurviveAFrameDrawnBeforeTheClearCompletes() throws Exception {
		ScatterPlot3D sp = new ScatterPlot3D(null, 1f);
		sp.setThrottleMs(0);

		// Old data, already committed by an earlier frame.
		for (int i = 0; i < 5; i++) {
			sp.add(0.1f * i, 0f, 0f, 0.5f);
		}
		AtomicReference<Exception> failure = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> {
			try {
				drain(sp);
			} catch (Exception e) {
				failure.set(e);
			}
		});
		flushEdt();
		assertEquals(5, sp.getPointCount());

		// Hold the EDT with a "frame" that is queued before clear()'s own EDT
		// callback, so that frame drains the new points first: the race.
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch frameDone = new CountDownLatch(1);
		SwingUtilities.invokeLater(() -> {
			try {
				release.await(5, TimeUnit.SECONDS);
				drain(sp);
			} catch (Exception e) {
				failure.set(e);
			} finally {
				frameDone.countDown();
			}
		});

		sp.clear(-1f, 1f, -1f, 1f, -1f, 1f); // off the EDT
		sp.add(0.5f, 0.5f, 0.5f, 0.2f);
		sp.add(-0.5f, 0.5f, 0.5f, 0.8f);
		release.countDown();

		assertTrue(frameDone.await(5, TimeUnit.SECONDS));
		flushEdt(); // let clear()'s EDT callback run
		if (failure.get() != null) {
			throw failure.get();
		}

		assertEquals(2, sp.getPointCount(), "the two points added after clear() must not be wiped out");
		assertEquals(2, sp.getTotalPointCount());
	}

	@Test
	void clearOnTheEdtEmptiesCommittedPointsAtOnce() throws Exception {
		ScatterPlot3D sp = new ScatterPlot3D(null, 1f);
		sp.add(0f, 0f, 0f, 0.5f);
		SwingUtilities.invokeAndWait(() -> {
			try {
				drain(sp);
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
			sp.clear(-1f, 1f, -1f, 1f, -1f, 1f);
			assertEquals(0, sp.getPointCount());
		});
	}
}
