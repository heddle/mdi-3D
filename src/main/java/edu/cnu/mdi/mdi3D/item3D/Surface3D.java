package edu.cnu.mdi.mdi3D.item3D;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

import com.jogamp.common.nio.Buffers;
import com.jogamp.opengl.GL;
import com.jogamp.opengl.GL2;
import com.jogamp.opengl.GL2ES1;
import com.jogamp.opengl.GLAutoDrawable;
import com.jogamp.opengl.fixedfunc.GLLightingFunc;
import com.jogamp.opengl.fixedfunc.GLMatrixFunc;
import com.jogamp.opengl.fixedfunc.GLPointerFunc;

import edu.cnu.mdi.mdi3D.panel.Panel3D;

/**
 * A smooth, lit, opaque surface with a color at each vertex, such as an
 * {@link IsoSurface}.
 * <p>
 * The light stays with the viewer, so turning the scene shows its shape from
 * every side. The mesh can be replaced as often as every frame. The surface can
 * also be cut open by a plane, and its inside is then lit too.
 * </p>
 */
public class Surface3D extends Item3D {

	private static final int STRIDE = IsoSurface.Mesh.FLOATS_PER_VERTEX * Buffers.SIZEOF_FLOAT;

	private volatile IsoSurface.Mesh _mesh;
	private volatile double[] _cut;

	/** What the buffers hold now. Only used while drawing. */
	private IsoSurface.Mesh _loaded;
	private FloatBuffer _vertices = Buffers.newDirectFloatBuffer(0);
	private IntBuffer _indices = Buffers.newDirectIntBuffer(0);

	/**
	 * Create a surface.
	 *
	 * @param panel3D the owner panel
	 * @param mesh    the triangles, or {@code null} for none yet
	 */
	public Surface3D(Panel3D panel3D, IsoSurface.Mesh mesh) {
		super(panel3D);
		_mesh = mesh;
	}

	/**
	 * Replace the mesh. This may be called on any thread, and does not redraw the
	 * panel. The arrays in the mesh must not be changed afterward.
	 *
	 * @param mesh the triangles, or {@code null} for none
	 */
	public void setMesh(IsoSurface.Mesh mesh) {
		_mesh = mesh;
	}

	/** @return the mesh, or {@code null} if there is none */
	public IsoSurface.Mesh getMesh() {
		return _mesh;
	}

	/**
	 * Cut the surface open, keeping the side of a plane where ax + by + cz + d is
	 * not negative.
	 *
	 * @param plane [a, b, c, d], or {@code null} to show all of the surface
	 * @throws IllegalArgumentException if the plane does not have four numbers
	 */
	public void setCut(double[] plane) {
		if (plane != null && plane.length != 4) {
			throw new IllegalArgumentException("A plane needs four numbers.");
		}
		_cut = plane == null ? null : plane.clone();
	}

	/** @return a copy of the plane that cuts the surface, or {@code null} if it is whole */
	public double[] getCut() {
		double[] cut = _cut;
		return cut == null ? null : cut.clone();
	}

	@Override
	public void draw(GLAutoDrawable drawable) {
		load(_mesh);
		if (_loaded == null || _loaded.indices().length == 0) {
			return;
		}
		GL2 gl = drawable.getGL().getGL2();
		gl.glPushAttrib(GL2.GL_ENABLE_BIT | GL2.GL_LIGHTING_BIT | GL2.GL_CURRENT_BIT | GL2.GL_TRANSFORM_BIT);
		gl.glPushClientAttrib((int) GL2.GL_CLIENT_VERTEX_ARRAY_BIT);
		try {
			double[] cut = _cut;
			if (cut != null) {
				gl.glClipPlane(GL2ES1.GL_CLIP_PLANE0, cut, 0);
				gl.glEnable(GL2ES1.GL_CLIP_PLANE0);
			}
			light(gl);
			gl.glEnableClientState(GLPointerFunc.GL_VERTEX_ARRAY);
			gl.glEnableClientState(GLPointerFunc.GL_NORMAL_ARRAY);
			gl.glEnableClientState(GLPointerFunc.GL_COLOR_ARRAY);
			gl.glVertexPointer(3, GL.GL_FLOAT, STRIDE, _vertices.position(0));
			gl.glNormalPointer(GL.GL_FLOAT, STRIDE, _vertices.position(3));
			gl.glColorPointer(3, GL.GL_FLOAT, STRIDE, _vertices.position(6));
			gl.glDrawElements(GL.GL_TRIANGLES, _loaded.indices().length, GL.GL_UNSIGNED_INT, _indices.position(0));
		} finally {
			_vertices.position(0);
			gl.glPopClientAttrib();
			gl.glPopAttrib();
		}
	}

	/** One light above the viewer's left shoulder, for both sides of the surface. */
	private static void light(GL2 gl) {
		gl.glMatrixMode(GLMatrixFunc.GL_MODELVIEW);
		gl.glPushMatrix();
		gl.glLoadIdentity();
		gl.glLightfv(GLLightingFunc.GL_LIGHT0, GLLightingFunc.GL_POSITION, new float[] { -0.4f, 0.6f, 1, 0 }, 0);
		gl.glPopMatrix();
		gl.glLightfv(GLLightingFunc.GL_LIGHT0, GLLightingFunc.GL_DIFFUSE, new float[] { 0.8f, 0.8f, 0.8f, 1 }, 0);
		gl.glLightfv(GLLightingFunc.GL_LIGHT0, GLLightingFunc.GL_AMBIENT, new float[] { 0, 0, 0, 1 }, 0);
		gl.glLightModelfv(GL2ES1.GL_LIGHT_MODEL_AMBIENT, new float[] { 0.35f, 0.35f, 0.35f, 1 }, 0);
		gl.glLightModeli(GL2.GL_LIGHT_MODEL_TWO_SIDE, GL.GL_TRUE);
		gl.glColorMaterial(GL.GL_FRONT_AND_BACK, GLLightingFunc.GL_AMBIENT_AND_DIFFUSE);
		gl.glEnable(GLLightingFunc.GL_COLOR_MATERIAL);
		gl.glEnable(GLLightingFunc.GL_LIGHTING);
		gl.glEnable(GLLightingFunc.GL_LIGHT0);
		gl.glEnable(GLLightingFunc.GL_NORMALIZE);
		gl.glShadeModel(GLLightingFunc.GL_SMOOTH);
	}

	/** Copies a new mesh to where OpenGL can read it, reusing the space if it is large enough. */
	private void load(IsoSurface.Mesh mesh) {
		if (mesh == _loaded) {
			return;
		}
		_loaded = mesh;
		if (mesh == null) {
			return;
		}
		if (_vertices.capacity() < mesh.vertices().length) {
			_vertices = Buffers.newDirectFloatBuffer(mesh.vertices().length * 5 / 4);
		}
		if (_indices.capacity() < mesh.indices().length) {
			_indices = Buffers.newDirectIntBuffer(mesh.indices().length * 5 / 4);
		}
		_vertices.clear();
		_vertices.put(mesh.vertices()).position(0);
		_indices.clear();
		_indices.put(mesh.indices()).position(0);
	}
}
