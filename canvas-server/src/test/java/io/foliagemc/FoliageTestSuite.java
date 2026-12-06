package io.foliagemc;

import org.junit.platform.suite.api.ExcludeClassNamePatterns;
import org.junit.platform.suite.api.SelectPackages;
import org.junit.platform.suite.api.Suite;
import org.junit.platform.suite.api.SuiteDisplayName;

@Suite
@SuiteDisplayName("FoliageMC tests")
@SelectPackages("io.foliagemc")
@ExcludeClassNamePatterns(".*TestSuite")
public class FoliageTestSuite {
}
