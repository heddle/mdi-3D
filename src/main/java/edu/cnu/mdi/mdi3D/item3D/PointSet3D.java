package edu.cnu.mdi.mdi3D.item3D;

import java.awt.Color;

import com.jogamp.opengl.GLAutoDrawable;

import edu.cnu.mdi.mdi3D.panel.Panel3D;
import edu.cnu.mdi.mdi3D.panel.Support3D;

/**
 * A set of same-color, same-size points, drawn as either square or circular
 * point sprites.
 */
public class PointSet3D extends Item3D {

	// the points as [x1, y1, z1, ..., xn, yn, zn]
	private float _coords[];


	// the point size
	private float _pointSize;

	// draw circular points?
	private boolean _circular;

	/**
	 * Create a set of same color and size points for use on a Panel3D.
	 *
	 * @param panel3D   the owner 3D panel
	 * @param coords    the points as [x1, y1, z1, ..., xn, yn, zn]
	 * @param color     the color of the points
	 * @param pointSize the drawing size of the points
	 * @param circular  if {@code true}, draw round point sprites; if {@code false}, square
	 */
	public PointSet3D(Panel3D panel3D, float[] coords, Color color, float pointSize, boolean circular) {
		super(panel3D);
		_coords = coords;
		// Store the color as the standard FILLCOLOR/FILLALPHA properties so
		// its alpha decides the render pass (see Panel3D) and so that
		// setFillColor/setFillAlpha (e.g. from AlphaSlider) take effect.
		if (color != null) {
			setFillColor(color);
		}
		_pointSize = pointSize;
		_circular = circular;
	}

	@Override
	public void draw(GLAutoDrawable drawable) {
		Support3D.drawPoints(drawable, _coords, getFillColor(), _pointSize, _circular);
	}

	/**
	 * Set the coordinates of the points.
	 *
	 * @param coords the points as [x1, y1, z1, ..., xn, yn, zn]
	 */
	public void setCoords(float[] coords) {
		_coords = coords;
	}

	/**
	 * Compute the centroid (mean position) of the points.
	 *
	 * @return the centroid as [x, y, z], or the origin when there are no points
	 */
	public float[] getCentroid() {
		int n = (_coords == null) ? 0 : _coords.length / 3;
		if (n == 0) {
			// Nothing to average yet (e.g. a set whose coordinates arrive later).
			return new float[] { 0f, 0f, 0f };
		}
		float cx = 0;
		float cy = 0;
		float cz = 0;
		for (int i = 0; i < n; i++) {
			cx += _coords[3 * i];
			cy += _coords[3 * i + 1];
			cz += _coords[3 * i + 2];
		}
		return new float[] { cx / n, cy / n, cz / n };
	}

	@Override
	public float[] getSortPoint() {
		return getCentroid();
	}


}
