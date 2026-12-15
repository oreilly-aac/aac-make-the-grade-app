package mtg.admin.testadmin.maintenance;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TestRepository extends JpaRepository<TestEntity, String>, TestCatalog, TestListing {

    @Override
    default Optional<TestView> findTest(String testId) {
        return findById(testId).map(TestView.class::cast);
    }

    @Override
    default List<TestView> listTests() {
        return new ArrayList<>(findAll(Sort.by("testId")));
    }
}
