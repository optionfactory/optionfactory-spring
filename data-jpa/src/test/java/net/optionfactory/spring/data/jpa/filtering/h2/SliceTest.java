package net.optionfactory.spring.data.jpa.filtering.h2;

import jakarta.inject.Inject;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.util.List;
import net.optionfactory.spring.data.jpa.filtering.FilterRequest;
import net.optionfactory.spring.data.jpa.test.TransactionalPhases;
import net.optionfactory.spring.data.jpa.filtering.WhitelistFilteringRepository;
import net.optionfactory.spring.data.jpa.filtering.filters.Sortable;
import net.optionfactory.spring.data.jpa.filtering.filters.TextCompare;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig(HibernateOnH2TestConfig.class)
@TransactionalPhases
public class SliceTest {

    @Entity
    @TextCompare(name = "byName", path = "name")
    @Sortable(name = "byId", path = "id")
    public static class Root {

        @Id
        public long id;
        public String name;

    }

    public interface SliceRepository extends JpaRepository<Root, Long>, WhitelistFilteringRepository<Root> {

        Slice<Root> findByName(String name, Pageable pr);

    }

    @Inject
    private SliceRepository repo;

    @BeforeEach
    public void setup() {
        repo.deleteAll();
        repo.save(entity(1, "TEST"));
        repo.save(entity(2, "TEST"));
        repo.save(entity(3, "TEST"));
        repo.save(entity(4, "TEST"));
        repo.save(entity(5, "TEST"));
        repo.save(entity(6, "TEST"));
        repo.save(entity(7, "OTHER"));
    }

    @Test
    public void firstSliceHasNoPrevious() {
        Pageable p = PageRequest.of(0, 2, Sort.by("id"));
        Slice<Root> findByName = repo.findByName("TEST", p);
        Assertions.assertFalse(findByName.hasPrevious(), "the first slice has no previous one");
        Assertions.assertTrue(findByName.hasContent(), "the first slice has content");
    }

    @Test
    public void firstSliceHasNext() {
        Pageable p = PageRequest.of(0, 2, Sort.by("id"));
        Slice<Root> findByName = repo.findByName("TEST", p);
        Assertions.assertTrue(findByName.hasNext(), "the first slice has a next one");
        Assertions.assertTrue(findByName.hasContent(), "the first slice has content");
    }

    @Test
    public void secondSliceHasPrevious() {
        Pageable p = PageRequest.of(1, 2, Sort.by("id"));
        Slice<Root> findByName = repo.findByName("TEST", p);
        Assertions.assertTrue(findByName.hasPrevious(), "the second slice has a previous one");
        Assertions.assertTrue(findByName.hasContent(), "the second slice has content");
    }

    @Test
    public void filteredSliceIsSortedByWhitelistedSorter() {
        final Slice<Root> slice = repo.findSlice(FilterRequest.builder().text("byName", f -> f.eq("TEST")).build(), PageRequest.of(1, 2, Sort.by(Sort.Order.desc("byId"))));
        Assertions.assertEquals(List.of(4L, 3L), slice.map(r -> r.id).getContent(), "the second slice of the filtered matches, by id descending");
        Assertions.assertTrue(slice.hasNext(), "two more matches follow");
    }

    @Test
    public void lastFilteredSliceFilledExactlyHasNoNext() {
        final Slice<Root> slice = repo.findSlice(FilterRequest.builder().text("byName", f -> f.eq("TEST")).build(), PageRequest.of(2, 2, Sort.by("byId")));
        Assertions.assertEquals(List.of(5L, 6L), slice.map(r -> r.id).getContent(), "the last two matches, excluding the filtered out entity");
        Assertions.assertFalse(slice.hasNext(), "no match follows the last slice");
    }

    private Root entity(long id, String name) {
        final var entity = new Root();
        entity.id = id;
        entity.name = name;
        return entity;
    }

}
