package mtg.admin.testadmin.maintenance;

import java.util.List;

/** Every student test, in test id order. */
public interface TestListing {

    List<TestView> listTests();
}
