package edu.cnu.mdi.mdi3D.item3D;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

class IsoSurfaceTest {

	private static final int NX = 41;
	private static final int NY = 37;
	private static final int NZ = 45;
	private static final float[] ORIGIN = { -2, -1.8f, -2.2f };
	private static final float[] SPACING = { 0.1f, 0.1f, 0.1f };

	private interface Field {
		double at(double x, double y, double z);
	}

	private static float[] sample(Field field) {
		float[] values = new float[NX * NY * NZ];
		for (int k = 0; k < NZ; k++) {
			for (int j = 0; j < NY; j++) {
				for (int i = 0; i < NX; i++) {
					values[i + NX * (j + NY * k)] = (float) field.at(ORIGIN[0] + 0.1 * i, ORIGIN[1] + 0.1 * j,
							ORIGIN[2] + 0.1 * k);
				}
			}
		}
		return values;
	}

	private static IsoSurface.Mesh find(Field field, float level) {
		return IsoSurface.find(sample(field), NX, NY, NZ, ORIGIN, SPACING, level, (from, to, share, rgb) -> {
			rgb[0] = 0.25f;
			rgb[1] = share;
			rgb[2] = 1;
		});
	}

	private static double x(IsoSurface.Mesh mesh, int corner, int part) {
		return mesh.vertices()[mesh.indices()[corner] * IsoSurface.Mesh.FLOATS_PER_VERTEX + part];
	}

	/** By the divergence theorem, which is right only if the surface is closed and faces outward. */
	private static double volume(IsoSurface.Mesh mesh) {
		double volume = 0;
		for (int c = 0; c < mesh.indices().length; c += 3) {
			volume += (x(mesh, c, 0) * (x(mesh, c + 1, 1) * x(mesh, c + 2, 2) - x(mesh, c + 1, 2) * x(mesh, c + 2, 1))
					+ x(mesh, c, 1) * (x(mesh, c + 1, 2) * x(mesh, c + 2, 0) - x(mesh, c + 1, 0) * x(mesh, c + 2, 2))
					+ x(mesh, c, 2) * (x(mesh, c + 1, 0) * x(mesh, c + 2, 1) - x(mesh, c + 1, 1) * x(mesh, c + 2, 0)))
					/ 6;
		}
		return volume;
	}

	/** How many triangles run along each edge one way, less the other way. All zero if there are no cracks. */
	private static int cracks(IsoSurface.Mesh mesh) {
		Map<String, Integer> edges = new HashMap<>();
		for (int c = 0; c < mesh.indices().length; c += 3) {
			for (int side = 0; side < 3; side++) {
				String a = key(mesh, c + side);
				String b = key(mesh, c + (side + 1) % 3);
				if (a.compareTo(b) < 0) {
					edges.merge(a + b, 1, Integer::sum);
				} else if (!a.equals(b)) {
					edges.merge(b + a, -1, Integer::sum);
				}
			}
		}
		return (int) edges.values().stream().filter(n -> n != 0).count();
	}

	private static String key(IsoSurface.Mesh mesh, int corner) {
		return "(" + (float) x(mesh, corner, 0) + "," + (float) x(mesh, corner, 1) + "," + (float) x(mesh, corner, 2) + ")";
	}

	@Test
	void sphere() {
		IsoSurface.Mesh mesh = find((x, y, z) -> -Math.sqrt(x * x + y * y + z * z), -1.23f);
		assertEquals(4 * Math.PI / 3 * Math.pow(1.23, 3), volume(mesh), 0.04);
		assertEquals(0, cracks(mesh));
		for (int v = 0; v < mesh.vertices().length; v += IsoSurface.Mesh.FLOATS_PER_VERTEX) {
			float[] p = mesh.vertices();
			double r = Math.sqrt(p[v] * p[v] + p[v + 1] * p[v + 1] + p[v + 2] * p[v + 2]);
			assertEquals(1.23, r, 0.003);
			assertEquals(1, (p[v] * p[v + 3] + p[v + 1] * p[v + 4] + p[v + 2] * p[v + 5]) / r, 1e-3, "faces outward");
			assertEquals(0.25f, p[v + 6]);
			assertTrue(p[v + 7] >= 0 && p[v + 7] <= 1);
		}
		assertTrue(mesh.vertices().length / 9 < mesh.triangleCount(), "vertices are shared");
	}

	@Test
	void torusAndSeparatePieces() {
		IsoSurface.Mesh torus = find((x, y, z) -> -Math.hypot(Math.hypot(x, y) - 1, z), -0.4f);
		assertEquals(2 * Math.PI * Math.PI * 0.16, volume(torus), 0.05);
		assertEquals(0, cracks(torus));
		IsoSurface.Mesh two = find((x, y, z) -> -Math.min(Math.hypot(Math.hypot(x, y), z - 1.03),
				Math.hypot(Math.hypot(x, y), z + 1.03)), -0.61f);
		assertEquals(2 * 4 * Math.PI / 3 * Math.pow(0.61, 3), volume(two), 0.03);
		assertEquals(0, cracks(two));
	}

	@Test
	void nothingThereAndBadGrids() {
		IsoSurface.Mesh none = find((x, y, z) -> 0, 1);
		assertEquals(0, none.triangleCount());
		assertThrows(IllegalArgumentException.class, () -> IsoSurface.find(new float[7], 2, 2, 2, ORIGIN, SPACING, 0, null));
		assertThrows(IllegalArgumentException.class, () -> IsoSurface.find(new float[2], 1, 1, 2, ORIGIN, SPACING, 0, null));
		assertThrows(IllegalArgumentException.class,
				() -> IsoSurface.find(new float[8], 2, 2, 2, ORIGIN, new float[] { 1, 0, 1 }, 0, null));
	}

	@Test
	void cutIsCopied() {
		Surface3D surface = new Surface3D(null, null);
		double[] plane = { 0, 1, 0, 0 };
		surface.setCut(plane);
		plane[1] = 5;
		assertArrayEquals(new double[] { 0, 1, 0, 0 }, surface.getCut());
		assertThrows(IllegalArgumentException.class, () -> surface.setCut(new double[3]));
	}
}
