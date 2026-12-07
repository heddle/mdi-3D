package edu.cnu.mdi.mdi3D.item3D;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Color;

import org.junit.jupiter.api.Test;

/**
 * Sphere, Cylinder and PointSet3D keep their color in the standard Item3D
 * fill properties, so its alpha decides the render pass and the generic
 * fill setters affect what is drawn. No OpenGL is needed: the items are
 * constructed without a panel and only their properties are inspected.
 */
class FillColorItemsTest {

	private static final Color TRANSLUCENT = new Color(255, 120, 40, 220);

	@Test
	void sphereUsesConstructorColorAsFill() {
		Sphere s = new Sphere(null, 0f, 0f, 0f, 1f, TRANSLUCENT);
		assertEquals(TRANSLUCENT, s.getFillColor());
		assertEquals(220, s.getFillAlpha());
	}

	@Test
	void cylinderUsesConstructorColorAsFill() {
		Cylinder c = new Cylinder(null, 0f, 0f, 0f, 1f, 1f, 1f, 0.1f, TRANSLUCENT);
		assertEquals(TRANSLUCENT, c.getFillColor());
		assertEquals(220, c.getFillAlpha());
	}

	@Test
	void pointSetUsesConstructorColorAsFill() {
		PointSet3D p = new PointSet3D(null, new float[] { 0f, 0f, 0f }, TRANSLUCENT, 2f, true);
		assertEquals(TRANSLUCENT, p.getFillColor());
		assertEquals(220, p.getFillAlpha());
	}

	@Test
	void fillAlphaSetterChangesTheDrawnColor() {
		// This is what AlphaSlider relies on.
		Sphere s = new Sphere(null, 0f, 0f, 0f, 1f, Color.RED);
		s.setFillAlpha(24);
		assertEquals(new Color(255, 0, 0, 24), s.getFillColor());
	}

	@Test
	void nullColorFallsBackToTheItemDefault() {
		Sphere s = new Sphere(null, 0f, 0f, 0f, 1f, null);
		assertEquals(255, s.getFillAlpha());
	}

	@Test
	void pointSetCentroidHandlesMissingOrEmptyCoordinates() {
		PointSet3D none = new PointSet3D(null, null, Color.RED, 1f, true);
		PointSet3D empty = new PointSet3D(null, new float[0], Color.RED, 1f, true);
		assertArrayEquals(new float[] { 0f, 0f, 0f }, none.getCentroid());
		assertArrayEquals(new float[] { 0f, 0f, 0f }, empty.getCentroid());
	}
}
