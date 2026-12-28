package edu.cnu.mdi.mdi3D.item3D;

import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * Finds the surface on which a quantity known on a regular grid has a given
 * value, as a mesh of triangles for a {@link Surface3D}.
 * <p>
 * Every grid cell is cut into six tetrahedra around one diagonal, and the
 * surface is found in each. Neighboring cells agree on the faces they share, so
 * the surface has no cracks. It is open only where it leaves the grid.
 * </p>
 * <p>
 * Normals come from the slope of the quantity and point toward lower values.
 * The class does not use OpenGL and may be called on any thread. The work is
 * shared among the available processors.
 * </p>
 */
public final class IsoSurface {

	/** The six ways from corner 000 to corner 111 of a cell, a bit at a time. */
	private static final int[][] TETRAHEDRA = { { 0, 1, 3, 7 }, { 0, 1, 5, 7 }, { 0, 2, 3, 7 }, { 0, 2, 6, 7 },
			{ 0, 4, 5, 7 }, { 0, 4, 6, 7 } };

	private static final int FLOATS = Mesh.FLOATS_PER_VERTEX;

	private IsoSurface() {
	}

	/**
	 * A mesh of triangles.
	 *
	 * @param vertices for each vertex its position, normal and color, as
	 *                 [x, y, z, nx, ny, nz, red, green, blue], with colors from 0 to 1
	 * @param indices  three vertex numbers for each triangle, counterclockwise
	 *                 seen from the side the normals point to
	 */
	public record Mesh(float[] vertices, int[] indices) {

		/** The number of values in {@link #vertices} that belong to one vertex. */
		public static final int FLOATS_PER_VERTEX = 9;

		/** @return the number of triangles */
		public int triangleCount() {
			return indices.length / 3;
		}
	}

	/** Chooses the color of each vertex. It may be called on several threads at once. */
	@FunctionalInterface
	public interface VertexColor {
		/**
		 * Give the color of a vertex, which lies between two grid points.
		 *
		 * @param from  the index of one grid point, as x + nx * (y + ny * z)
		 * @param to    the index of the other
		 * @param share how far the vertex is from the first to the second, from 0 to 1
		 * @param rgb   receives red, green and blue, from 0 to 1
		 */
		void color(int from, int to, float share, float[] rgb);
	}

	/**
	 * Find a surface.
	 *
	 * @param values  the quantity at each grid point, in the order x + nx * (y + ny * z)
	 * @param nx      the number of grid points in x, at least 2
	 * @param ny      the number of grid points in y, at least 2
	 * @param nz      the number of grid points in z, at least 2
	 * @param origin  the position of the first grid point, as [x, y, z]
	 * @param spacing the distance between grid points, as [dx, dy, dz], all positive
	 * @param level   the value of the quantity on the surface
	 * @param color   the color of each vertex
	 * @return the surface, which has no triangles if the level is not reached
	 * @throws IllegalArgumentException if the sizes do not make sense
	 */
	public static Mesh find(float[] values, int nx, int ny, int nz, float[] origin, float[] spacing, float level,
			VertexColor color) {
		if (nx < 2 || ny < 2 || nz < 2 || values.length != (long) nx * ny * nz) {
			throw new IllegalArgumentException("The grid must have at least 2 points each way, and a value for each.");
		}
		if (!(spacing[0] > 0 && spacing[1] > 0 && spacing[2] > 0)) {
			throw new IllegalArgumentException("The spacing must be positive.");
		}
		Slab[] slabs = IntStream.range(0, nz - 1).parallel().mapToObj(k -> {
			Slab slab = new Slab(values, nx, ny, nz, origin, spacing, level, color, k);
			slab.fill();
			return slab;
		}).toArray(Slab[]::new);
		int floats = 0;
		int corners = 0;
		for (Slab slab : slabs) {
			floats += slab.floats;
			corners += slab.corners;
		}
		float[] vertices = new float[floats];
		int[] indices = new int[corners];
		int f = 0;
		int c = 0;
		for (Slab slab : slabs) {
			int first = f / FLOATS;
			for (int i = 0; i < slab.corners; i++) {
				indices[c++] = first + slab.indices[i];
			}
			System.arraycopy(slab.vertices, 0, vertices, f, slab.floats);
			f += slab.floats;
		}
		return new Mesh(vertices, indices);
	}

	/** One layer of cells. Vertices are shared within it. */
	private static final class Slab {

		private final float[] values;
		private final int nx;
		private final int ny;
		private final int nz;
		private final float[] origin;
		private final float[] spacing;
		private final float level;
		private final VertexColor color;
		private final int layer;

		float[] vertices = new float[0];
		int floats;
		int[] indices = new int[0];
		int corners;

		/** The vertex on each edge, plus 1, by where the edge starts and which of the 7 ways it goes. */
		private int[] known;
		private final float[] rgb = new float[3];
		private final float[] a = new float[3];
		private final float[] b = new float[3];

		Slab(float[] values, int nx, int ny, int nz, float[] origin, float[] spacing, float level, VertexColor color,
				int layer) {
			this.values = values;
			this.nx = nx;
			this.ny = ny;
			this.nz = nz;
			this.origin = origin;
			this.spacing = spacing;
			this.level = level;
			this.color = color;
			this.layer = layer;
		}

		private int point(int cell, int corner) {
			return cell + (corner & 1) + (corner >> 1 & 1) * nx + (corner >> 2) * nx * ny;
		}

		void fill() {
			int[] in = new int[4];
			int[] out = new int[4];
			for (int j = 0; j < ny - 1; j++) {
				for (int i = 0; i < nx - 1; i++) {
					int cell = i + nx * (j + ny * layer);
					int above = 0;
					for (int corner = 0; corner < 8; corner++) {
						if (values[point(cell, corner)] > level) {
							above |= 1 << corner;
						}
					}
					if (above == 0 || above == 255) {
						continue;
					}
					for (int[] t : TETRAHEDRA) {
						int inside = 0;
						int outside = 0;
						for (int corner : t) {
							if ((above >> corner & 1) == 1) {
								in[inside++] = corner;
							} else {
								out[outside++] = corner;
							}
						}
						if (inside == 1) {
							triangle(edge(cell, in[0], out[0]), edge(cell, in[0], out[1]), edge(cell, in[0], out[2]));
						} else if (inside == 3) {
							triangle(edge(cell, in[0], out[0]), edge(cell, in[1], out[0]), edge(cell, in[2], out[0]));
						} else if (inside == 2) {
							int p = edge(cell, in[0], out[0]);
							int q = edge(cell, in[0], out[1]);
							int r = edge(cell, in[1], out[1]);
							int s = edge(cell, in[1], out[0]);
							triangle(p, q, r);
							triangle(p, r, s);
						}
					}
				}
			}
			known = null;
		}

		/** The vertex on the edge between two corners of a cell. */
		private int edge(int cell, int one, int other) {
			// The corners of a tetrahedron only ever gain bits, so the smaller one is where the edge starts.
			int start = Math.min(one, other);
			int from = point(cell, start);
			if (known == null) {
				known = new int[2 * nx * ny * 7];
			}
			int key = (from - layer * nx * ny) * 7 + (one ^ other) - 1;
			if (known[key] == 0) {
				known[key] = add(from, point(cell, Math.max(one, other))) + 1;
			}
			return known[key] - 1;
		}

		private int add(int from, int to) {
			if (floats == vertices.length) {
				vertices = Arrays.copyOf(vertices, Math.max(512 * FLOATS, 2 * vertices.length));
			}
			float share = (level - values[from]) / (values[to] - values[from]);
			slope(from, a);
			slope(to, b);
			float x = b[0] * share + a[0] * (1 - share);
			float y = b[1] * share + a[1] * (1 - share);
			float z = b[2] * share + a[2] * (1 - share);
			float size = -(float) Math.sqrt(x * x + y * y + z * z);
			if (size == 0) {
				size = -1;
			}
			color.color(from, to, share, rgb);
			vertices[floats] = place(0, from % nx, to % nx, share);
			vertices[floats + 1] = place(1, from / nx % ny, to / nx % ny, share);
			vertices[floats + 2] = place(2, from / (nx * ny), to / (nx * ny), share);
			vertices[floats + 3] = x / size;
			vertices[floats + 4] = y / size;
			vertices[floats + 5] = z / size;
			System.arraycopy(rgb, 0, vertices, floats + 6, 3);
			floats += FLOATS;
			return floats / FLOATS - 1;
		}

		private float place(int axis, int from, int to, float share) {
			return origin[axis] + spacing[axis] * (from + share * (to - from));
		}

		/** How fast the quantity rises each way at a grid point. */
		private void slope(int at, float[] slope) {
			int i = at % nx;
			int j = at / nx % ny;
			int k = at / (nx * ny);
			slope[0] = along(at, i, nx, 1) / spacing[0];
			slope[1] = along(at, j, ny, nx) / spacing[1];
			slope[2] = along(at, k, nz, nx * ny) / spacing[2];
		}

		private float along(int at, int place, int count, int step) {
			int low = place > 0 ? at - step : at;
			int high = place < count - 1 ? at + step : at;
			return (values[high] - values[low]) / (place > 0 && place < count - 1 ? 2 : 1);
		}

		/** Adds a triangle, turned to face the way its normals point. */
		private void triangle(int p, int q, int r) {
			if (corners + 3 > indices.length) {
				indices = Arrays.copyOf(indices, Math.max(3 * 512, 2 * indices.length));
			}
			int i = p * FLOATS;
			int j = q * FLOATS;
			int k = r * FLOATS;
			float[] v = vertices;
			float ux = v[j] - v[i];
			float uy = v[j + 1] - v[i + 1];
			float uz = v[j + 2] - v[i + 2];
			float wx = v[k] - v[i];
			float wy = v[k + 1] - v[i + 1];
			float wz = v[k + 2] - v[i + 2];
			float facing = (uy * wz - uz * wy) * (v[i + 3] + v[j + 3] + v[k + 3])
					+ (uz * wx - ux * wz) * (v[i + 4] + v[j + 4] + v[k + 4])
					+ (ux * wy - uy * wx) * (v[i + 5] + v[j + 5] + v[k + 5]);
			indices[corners++] = p;
			indices[corners++] = facing >= 0 ? q : r;
			indices[corners++] = facing >= 0 ? r : q;
		}
	}
}
