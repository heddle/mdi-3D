package edu.cnu.mdi.mdi3D.panel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.awt.GraphicsEnvironment;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import jogamp.nativewindow.macosx.OSXUtil;

class GLStartupTest {

	/**
	 * Runs in a process of its own, because OpenGL starts only once in each, and
	 * so that a freeze can be ended.
	 */
	@Test
	@EnabledOnOs(OS.MAC)
	void firstPanelDoesNotFreezeWhileTheMainThreadWaitsForSwing() throws Exception {
		assumeFalse(GraphicsEnvironment.isHeadless());
		Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
				"-cp", System.getProperty("java.class.path"), Scenario.class.getName()).inheritIO().start();
		try {
			assertTrue(process.waitFor(30, TimeUnit.SECONDS), "creating the first Panel3D froze");
			assertEquals(0, process.exitValue());
		} finally {
			process.destroyForcibly();
		}
	}

	/** The main thread asks Swing something just before Swing makes a panel. */
	static final class Scenario {
		public static void main(String[] args) throws Exception {
			// Start the window toolkit, and JOGL's link to the main thread.
			SwingUtilities.invokeAndWait(() -> new JFrame().pack());
			OSXUtil.initSingleton();
			SwingUtilities.invokeAndWait(() -> {
				OSXUtil.RunOnMainThread(false, false, () -> {
					try {
						SwingUtilities.invokeAndWait(() -> { });
					} catch (Exception e) {
						throw new IllegalStateException(e);
					}
				});
				try {
					// Long enough for the main thread to be waiting.
					Thread.sleep(300);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
				new Panel3D(0, 0, 0, 0, 0, -3);
			});
			System.exit(0);
		}
	}
}
