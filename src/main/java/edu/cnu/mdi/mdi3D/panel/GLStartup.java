package edu.cnu.mdi.mdi3D.panel;

import java.awt.EventQueue;
import java.awt.SecondaryLoop;
import java.awt.Toolkit;
import java.util.Locale;

import com.jogamp.opengl.GLProfile;

/**
 * Starts OpenGL without freezing a macOS application.
 *
 * <p>
 * JOGL's one-time startup on macOS runs code on the system's main thread and
 * waits for it. The main thread may itself be waiting for the Swing event
 * thread, for example to answer an accessibility query. Starting OpenGL on the
 * event thread can therefore make both wait forever.
 * </p>
 */
final class GLStartup {

	private static volatile boolean finished;

	private GLStartup() {
	}

	/**
	 * Returns once JOGL has started, or failed to. A failure is not reported
	 * here: JOGL throws again when it is next used.
	 *
	 * <p>
	 * On the macOS event thread, the first call starts JOGL on another thread and
	 * keeps handling events until it is done, as a modal dialog does.
	 * </p>
	 */
	static void ensureStarted() {
		if (finished) {
			return;
		}
		if (EventQueue.isDispatchThread() && isMac()) {
			SecondaryLoop loop = Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop();
			Thread starter = new Thread(() -> {
				try {
					start();
				} finally {
					// Queued, so it cannot run before the loop has been entered.
					EventQueue.invokeLater(loop::exit);
				}
			}, "OpenGL startup");
			starter.setDaemon(true);
			starter.start();
			loop.enter();
		} else {
			start();
		}
	}

	private static void start() {
		try {
			GLProfile.initSingleton();
		} catch (Throwable t) {
			// Panel3D meets the same failure next, and reports it.
		} finally {
			finished = true;
		}
	}

	private static boolean isMac() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");
	}
}
