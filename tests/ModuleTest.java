package io.github.berucrypt02.iossignalnext;

import org.junit.Test;

public class ModuleTest {
    @Test public void statusBar() throws Exception { Check.main(new String[0]); }
    @Test public void presets() throws Exception { CheckPresets.main(new String[0]); }
    @Test public void releases() throws Exception { CheckReleases.main(new String[0]); }
}
