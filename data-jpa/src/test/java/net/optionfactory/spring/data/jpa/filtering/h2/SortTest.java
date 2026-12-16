package net.optionfactory.spring.data.jpa.filtering.h2;

import jakarta.inject.Inject;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.List;
import java.util.stream.Collectors;
import net.optionfactory.spring.data.jpa.filtering.FilterRequest;
import net.optionfactory.spring.data.jpa.filtering.h2.HibernateOnH2TestConfig;
import net.optionfactory.spring.data.jpa.test.TransactionalPhases;
import net.optionfactory.spring.data.jpa.filtering.WhitelistFilteringRepository;
import net.optionfactory.spring.data.jpa.filtering.filters.Sortable;
import net.optionfactory.spring.data.jpa.filtering.filters.spi.InvalidSortRequest;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.ExampleMatcher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig(HibernateOnH2TestConfig.class)
@TransactionalPhases
public class SortTest {

    @Entity
    @Sortable(name = "byA", path = "a")
    @Sortable(name = "byB", path = "b")
    public static class EntityForSort {

        @Id
        public long id;
        public long a;
        public String b;
    }

    public interface EntityForSortRepository extends JpaRepository<EntityForSort, Long>, WhitelistFilteringRepository<EntityForSort>, JpaSpecificationExecutor<EntityForSort> {
    }

    @Inject
    private EntityForSortRepository repo;

    @BeforeEach
    public void setup() {
        repo.save(entity(1, 2, "A"));
        repo.save(entity(2, 1, "B"));
        repo.save(entity(3, 1, "C"));
        repo.save(entity(4, 1, "D"));
        repo.save(entity(5, 2, "E"));
        repo.save(entity(6, 2, "F"));
    }

    @Test
    public void canSortWithGivenOrders() {
        final Sort sort = Sort.by(Sort.Order.asc("byA"), Sort.Order.desc("byB"));
        final List<EntityForSort> all = repo.findAll(sort);
        final List<String> expected = List.of("D", "C", "B", "F", "E", "A");
        Assertions.assertEquals(expected, all.stream().map(e -> e.b).collect(Collectors.toList()), "whitelisted sorters order by a ascending, then by b descending");
    }

    @Test
    public void canSortWithSpecificationOrders() {
        final List<EntityForSort> all = repo.findAll(new EvenIdFirst(), FilterRequest.unfiltered());
        final List<String> expected = List.of("B", "D", "F", "A", "C", "E");
        Assertions.assertEquals(expected, all.stream().map(e -> e.b).collect(Collectors.toList()), "the specification's own orders are applied when no sort is requested");
    }

    @Test
    public void canSortWithSpecificationFiltersAndThenGivenOrders() {
        final Sort sort = Sort.by(Sort.Order.asc("byA"), Sort.Order.desc("byB"));
        final List<EntityForSort> all = repo.findAll(new EvenIdFirst(), FilterRequest.unfiltered(), sort);
        final List<String> expected = List.of("D", "B", "F", "C", "E", "A");
        Assertions.assertEquals(expected, all.stream().map(e -> e.b).collect(Collectors.toList()), "the specification's orders come first, then the requested ones");
    }

    @Test
    public void canSortWithSpecificationAndThenGivenOrders() {
        final Sort sort = Sort.by(Sort.Order.asc("byA"), Sort.Order.desc("byB"));
        final List<EntityForSort> all = repo.findAll(new EvenIdFirst(), sort);
        final List<String> expected = List.of("D", "B", "F", "C", "E", "A");
        Assertions.assertEquals(expected, all.stream().map(e -> e.b).collect(Collectors.toList()), "the specification's orders come first, then the requested ones");
    }

    @Test
    public void canSortWithSpecificationAndThenPagination() {
        final Sort sort = Sort.by(Sort.Order.asc("byA"), Sort.Order.desc("byB"));
        final PageRequest pr = PageRequest.of(0, 10, sort);
        final Page<EntityForSort> all = repo.findAll(new EvenIdFirst(), pr);
        final List<String> expected = List.of("D", "B", "F", "C", "E", "A");
        Assertions.assertEquals(expected, all.stream().map(e -> e.b).collect(Collectors.toList()), "the specification's orders come first, then the pageable's ones");
    }

    @Test
    public void canSortPageWithGivenOrders() {
        final Sort sort = Sort.by(Sort.Order.asc("byA"), Sort.Order.desc("byB"));
        final Page<EntityForSort> page = repo.findAll(PageRequest.of(0, Integer.MAX_VALUE, sort));
        final List<String> expected = List.of("D", "C", "B", "F", "E", "A");
        Assertions.assertEquals(expected, page.stream().map(e -> e.b).collect(Collectors.toList()), "a page is ordered by the pageable's whitelisted sorters");
    }

    @Test
    public void canSortPageWithSpecificationAndThenGivenOrders() {
        final Sort sort = Sort.by(Sort.Order.asc("byA"), Sort.Order.desc("byB"));
        final Page<EntityForSort> page = repo.findAll(new EvenIdFirst(), FilterRequest.unfiltered(), PageRequest.of(0, Integer.MAX_VALUE, sort));
        final List<String> expected = List.of("D", "B", "F", "C", "E", "A");
        Assertions.assertEquals(expected, page.stream().map(e -> e.b).collect(Collectors.toList()), "the specification's orders come first, then the pageable's ones on a filtered page");
    }

    @Test
    public void fluentQueriesSortBySorterName() {
        final Sort sort = Sort.by(Sort.Order.asc("byA"), Sort.Order.desc("byB"));
        final List<EntityForSort> bySpecification = repo.findBy(Specification.unrestricted(), q -> q.sortBy(sort).all());
        final List<EntityForSort> byExample = repo.findBy(Example.of(new EntityForSort(), ExampleMatcher.matching().withIgnorePaths("id", "a")), q -> q.sortBy(sort).all());
        final List<String> expected = List.of("D", "C", "B", "F", "E", "A");
        Assertions.assertEquals(expected, bySpecification.stream().map(e -> e.b).toList(), "a fluent query by specification is ordered by whitelisted sorters");
        Assertions.assertEquals(expected, byExample.stream().map(e -> e.b).toList(), "a fluent query by example is ordered by whitelisted sorters");
    }

    @Test
    public void fluentQueriesRejectEntityProperties() {
        final var thrown = Assertions.assertThrows(InvalidDataAccessApiUsageException.class, () -> repo.findBy(Specification.unrestricted(), q -> q.page(PageRequest.of(0, 10, Sort.by("a")))), "spring wraps the rejection of a sort by entity property");
        Assertions.assertInstanceOf(InvalidSortRequest.class, thrown.getCause(), "an entity property is not a whitelisted sorter");
    }

    @Test
    public void unsafeOrdersBypassTheWhitelist() {
        final Sort sort = Sort.by("byA").and(JpaSort.unsafe(Sort.Direction.DESC, "b"));
        final List<String> expected = List.of("D", "C", "B", "F", "E", "A");
        Assertions.assertEquals(expected, repo.findAll(sort).stream().map(e -> e.b).toList(), "the unsafe order sorts by the entity property, after the whitelisted sorter");
        Assertions.assertEquals(expected, repo.findBy(Specification.unrestricted(), q -> q.sortBy(sort).all()).stream().map(e -> e.b).toList(), "a fluent query keeps the unsafe order too");
    }

    /// Orders even ids first, through its own `ORDER BY`.
    ///
    /// Uses `CriteriaBuilder.function("mod", ...)` rather than `CriteriaBuilder.mod`: since Hibernate
    /// 7.3.0.Final criteria type checks are stricter and `mod` only accepts `Integer` expressions, so
    /// `criteriaBuilder.mod(root.get("id").as(Integer.class), 2)` is no longer valid on a `long` id.
    private static class EvenIdFirst implements Specification<EntityForSort> {

        @Override
        public Predicate toPredicate(Root<EntityForSort> root, CriteriaQuery<?> query, CriteriaBuilder criteriaBuilder) {
            query.orderBy(
                    criteriaBuilder.asc(
                            criteriaBuilder.selectCase()
                                    .when(criteriaBuilder.equal(
                                            criteriaBuilder.function("mod", Long.class, root.get("id"), criteriaBuilder.literal(2L)),
                                            0), 0)
                                    .otherwise(1)
                    )
            );
            return null;
        }
    }

    private static EntityForSort entity(long id, long a, String b) {
        final EntityForSort entity = new EntityForSort();
        entity.id = id;
        entity.a = a;
        entity.b = b;
        return entity;
    }
}
