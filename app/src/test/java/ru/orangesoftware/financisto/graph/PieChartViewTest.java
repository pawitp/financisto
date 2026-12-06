package ru.orangesoftware.financisto.graph;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PieChartViewTest {

    @Test
    public void keeps_proportional_sweeps_when_no_slice_is_tiny() {
        float[] sweeps = PieChartView.sweeps(new float[]{3, 1}, 4, 3f);
        assertEquals(270f, sweeps[0], 0.001f);
        assertEquals(90f, sweeps[1], 0.001f);
    }

    @Test
    public void gives_tiny_slices_a_minimum_sweep_and_still_fills_the_circle() {
        float[] sweeps = PieChartView.sweeps(new float[]{999, 1, 0}, 1000, 3f);
        assertEquals(3f, sweeps[1], 0.001f);
        assertEquals(0f, sweeps[2], 0.001f);
        assertEquals(360f, sweeps[0] + sweeps[1] + sweeps[2], 0.001f);
    }

}
