package com.kyant.backdrop.catalog.components;

import org.junit.Test;
import static org.junit.Assert.*;

public class SliderTrackTest {
    @Test public void grabbingTheThumbOffCenterDoesNotJump() {
        for(boolean rtl : new boolean[]{false,true}) {
            var track = new SliderTrack(184,40,rtl);
            for(float offset : new float[]{-17,0,17}) {
                float touch = track.center(.5f) + offset;
                float grab = track.thumbOffset(touch,.5f);
                assertEquals(offset,grab,.001f);
                assertEquals(.5f,track.fraction(touch-grab),.001f);
                assertEquals(rtl ? .25f : .75f,track.fraction(touch+34-grab),.001f);
            }
            assertTrue(Float.isNaN(track.thumbOffset(25,.5f)));
        }
    }

    @Test public void thumbStaysInsideTrackEvenWhenPressed() {
        for (int width : new int[]{64,120,184,240,460}) {
            var track = new SliderTrack(width,40,false);
            for (int n=0;n<=100;n++) {
                float x=track.center(n/100f);
                assertTrue(x>=track.thumbWidth*0.6f-0.001f);
                assertTrue(x<=width-track.thumbWidth*0.6f+0.001f);
                assertEquals(n/100f,track.fraction(x),0.001f);
            }
        }
    }

    @Test public void tapsAndDragsReachBothEndsInEitherDirection() {
        var track = new SliderTrack(184,40,false);
        var rtl = new SliderTrack(184,40,true);
        assertEquals(0f,track.fraction(-1),0f);
        assertEquals(1f,track.fraction(185),0f);
        assertEquals(0.5f,track.fraction(92),0.001f);
        assertEquals(1f,rtl.fraction(0),0f);
        assertEquals(0f,rtl.fraction(184),0f);
        assertEquals(track.center(.75f),rtl.center(.25f),0.001f);
        assertEquals(0f,new SliderTrack(0,40,true).fraction(0),0f);
    }
}
