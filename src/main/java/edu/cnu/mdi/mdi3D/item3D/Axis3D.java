package edu.cnu.mdi.mdi3D.item3D;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;

import com.jogamp.opengl.GL2;
import com.jogamp.opengl.GLAutoDrawable;

import edu.cnu.mdi.format.DoubleFormat;
import edu.cnu.mdi.mdi3D.panel.Panel3D;
import edu.cnu.mdi.mdi3D.panel.TextRendering3D;

/**
 * A single Cartesian axis: a {@link Line3D} from {@code vmin} to {@code vmax}
 * along one of the {@link AxisType} directions, with major tick marks (added
 * as {@link Line3D} children) and a lazily-created {@link TextRendering3D} for
 * the axis label and per-tick value labels.
 */
public class Axis3D extends Line3D {

	// the type of axis
	private final AxisType _type;

	// length of major ticks
	private static final float MAJTICKLENFRAC = 0.01f;
	private final float _tickLen;
	private final int _numTick;
	private Line3D _lines1[];

    // number of decimals for tick mark labels
	// skip if negative
	private final int _numDec;

	// limits and step
	private final float _valMin;
	private final float _valMax;
	private float _del;
	private float _vals[];

	// offset to shift axis (hack)
	private final float _offset;

	/** possible types of axes */
	public enum AxisType {
		X_AXIS, Y_AXIS, Z_AXIS
	}

	/** label text renderer, created lazily on the GL thread */
	private TextRendering3D _text;

	// if null will use default
	private final String _label;

	/**
	 * Create a coordinate axis
	 *
	 * @param panel3D   the owner 3D panel
	 * @param type      the type
	 * @param label     axis label; if {@code null}, defaults to "x"/"y"/"z" based on {@code type}
	 * @param vmin      the minimum value
	 * @param vmax      the maximum value
	 * @param color     the color of the axes
	 * @param lineWidth the line width
	 * @param numTicks  the number of ticks
	 * @param tickColor the color of the ticks
	 * @param textColor the text color
	 * @param font      the text font
	 * @param numDec    the number of decimals to display
	 */
	public Axis3D(Panel3D panel3D, AxisType type, String label, float vmin, float vmax, Color color, float lineWidth,
			int numTicks, Color tickColor, Color textColor, Font font, int numDec) {
		this(panel3D, type, label, vmin, vmax, 0f, color, lineWidth, numTicks, tickColor, textColor, font, numDec);
	}

	/**
	 * Create a coordinate axis
	 *
	 * @param panel3D   the owner 3D panel
	 * @param type      the type
	 * @param label     axis label; if {@code null}, defaults to "x"/"y"/"z" based on {@code type}
	 * @param vmin      the minimum value
	 * @param vmax      the maximum value
	 * @param offset    value added to each tick label (does not affect drawn geometry)
	 * @param color     the color of the axes
	 * @param lineWidth the line width
	 * @param numTicks  the number of ticks
	 * @param tickColor the color of the ticks
	 * @param textColor the text color
	 * @param font      the text font
	 * @param numDec    the number of decimals to display
	 */
	public Axis3D(Panel3D panel3D, AxisType type, String label, float vmin, float vmax, float offset, Color color,
			float lineWidth, int numTicks, Color tickColor, Color textColor, Font font, int numDec) {
		super(panel3D, getEndpoints(type, vmin, vmax), color, lineWidth);
		_type = type;
		_label = label;
		_numDec = numDec;
		_tickLen = MAJTICKLENFRAC * (vmax - vmin);
		_numTick = numTicks;

		_valMin = vmin;
		_valMax = vmax;

		_offset = offset;
		if (numTicks > 1) {
			_del = (vmax - vmin) / (numTicks - 1);
			addMajorTicks(color, tickColor, lineWidth);
		}

		setTextColor(textColor);
		setFont(font);
	}

	// add major tick marks as child items
	private void addMajorTicks(Color color, Color tickColor, float lineWidth) {

		_vals = new float[_numTick];
		_lines1 = new Line3D[_numTick];
        Line3D[] _lines2 = new Line3D[_numTick];

		_vals[0] = _valMin;
		_vals[_numTick - 1] = _valMax;
		for (int i = 1; i < (_numTick - 1); i++) {
			_vals[i] = _valMin + _del * i;
		}

		Panel3D p3d = getPanel3D();

		// crosses at ticks
		for (int i = 0; i < _numTick; i++) {

			_lines1[i] = null;
			_lines2[i] = null;

			if (Math.abs(_vals[i]) > 1.0e-4) {

				switch (_type) {
				case X_AXIS:
					_lines1[i] = new Line3D(p3d, _vals[i], _tickLen, 0, _vals[i], -_tickLen, 0, tickColor, lineWidth);
					_lines2[i] = new Line3D(p3d, _vals[i], 0, _tickLen, _vals[i], 0, -_tickLen, tickColor, lineWidth);
					break;

				case Y_AXIS:
					_lines1[i] = new Line3D(p3d, 0, _vals[i], _tickLen, 0, _vals[i], -_tickLen, tickColor, lineWidth);
					_lines2[i] = new Line3D(p3d, _tickLen, _vals[i], 0, -_tickLen, _vals[i], 0, tickColor, lineWidth);
					break;

				case Z_AXIS:
					_lines1[i] = new Line3D(p3d, _tickLen, 0, _vals[i], -_tickLen, 0, _vals[i], tickColor, lineWidth);
					_lines2[i] = new Line3D(p3d, 0, _tickLen, _vals[i], 0, -_tickLen, _vals[i], tickColor, lineWidth);
					break;
				}
			} // > 1.0e-4
		}

		for (int i = 0; i < _numTick; i++) {
			if (_lines1[i] != null) {
				addChild(_lines1[i]);
			}
			if (_lines2[i] != null) {
				addChild(_lines2[i]);
			}
		}
	}

	/** Releases the lazily-created label {@link TextRendering3D} and its GPU texture atlas. */
	@Override
	protected void dispose(GLAutoDrawable drawable) {
		if (_text != null) {
			_text.dispose();
			_text = null;
		}
	}

	@Override
	public void draw(GLAutoDrawable drawable) {
		super.draw(drawable);
		GL2 gl = drawable.getGL().getGL2();

		// now the text
		String s = _label;

		if (s == null) {
			switch (_type) {
			case X_AXIS:
				s = "x";
				break;
			case Y_AXIS:
				s = "y";
				break;
			case Z_AXIS:
				s = "z";
				break;
			}
		}

		if (_text == null) {
			_text = new TextRendering3D(getFont());
		}

		// Plain text in the item's text color: no shadow or outline, and no
		// viewport clipping, which matches how axis labels have always looked.
		TextRendering3D.Style style = new TextRendering3D.Style(getTextColor(), null, 1, false, false);

		// Labels sit 4 pixels right of, and one line plus 4 pixels below, the
		// projected anchor point.
		FontMetrics fm = _panel3D.getFontMetrics(getFont());
		int dx = 4;
		int dy = -(fm.getHeight() + 4);

		float extend[] = new float[3];
		double extLen = Math.abs(Math.max(getX1(), Math.max(getY1(), getZ1()))) / 10;
		extendedPoint(1, (float) extLen, extend);

		// One text pass for the title and every tick label. drawWorld captures
		// the 3D matrices on its first call, before the pass switches to screen
		// space, so all labels are projected with the scene's transform.
		_text.begin(drawable);
		try {
			_text.drawWorld(_panel3D, gl, s, extend[0], extend[1], extend[2], dx, dy, TextRendering3D.Anchor.LEFT,
					style);

			// axis values (_lines1 is null when the axis has fewer than two ticks)
			if (_numDec >= 0 && _lines1 != null) {
				for (int i = 0; i < _numTick; i++) {
					if (_lines1[i] != null) {
						String v = DoubleFormat.doubleFormat(_vals[i] + _offset, _numDec);
						_text.drawWorld(_panel3D, gl, v, _lines1[i].getX1(), _lines1[i].getY1(), _lines1[i].getZ1(),
								dx, dy, TextRendering3D.Anchor.LEFT, style);
					}
				}
			}
		} finally {
			_text.end();
		}
	}

	private static float[] getEndpoints(AxisType type, float vmin, float vmax) {
		float coords[] = new float[6];
		for (int i = 0; i < 6; i++) {
			coords[i] = 0f;
		}

		switch (type) {

		case X_AXIS:
			coords[0] = vmin;
			coords[3] = vmax;
			break;

		case Y_AXIS:
			coords[1] = vmin;
			coords[4] = vmax;
			break;

		case Z_AXIS:
			coords[2] = vmin;
			coords[5] = vmax;
			break;
		}

		return coords;
	}

	/**
	 * Get the type of axis
	 *
	 * @return the type of axis
	 */
	public AxisType getType() {
		return _type;
	}

}
