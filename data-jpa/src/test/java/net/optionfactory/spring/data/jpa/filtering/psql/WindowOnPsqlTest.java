package net.optionfactory.spring.data.jpa.filtering.psql;

import jakarta.inject.Inject;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.util.ArrayList;
import java.util.List;
import net.optionfactory.spring.data.jpa.filtering.FilterRequest;
import net.optionfactory.spring.data.jpa.filtering.WhitelistFilteringRepository;
import net.optionfactory.spring.data.jpa.filtering.filters.Sortable;
import net.optionfactory.spring.data.jpa.test.TransactionalPhases;
import net.optionfactory.spring.data.jpa.test.containers.SharedContainer;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Window;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/// Postgres orders nulls as the greatest values, unlike H2: keyset scrolling with `NATIVE` null
/// handling must follow the database.
@SharedContainer(HibernateOnPsqlTestConfig.Postgres.class)
@SpringJUnitConfig(HibernateOnPsqlTestConfig.class)
@TransactionalPhases
public class WindowOnPsqlTest {

    @Entity
    @Sortable(name = "byRank", path = "rank")
    @Sortable(name = "byId", path = "id")
    public static class Ranked {

        @Id
        public long id;
        public Integer rank;
    }

    public interface RankedRepository extends JpaRepository<Ranked, Long>, WhitelistFilteringRepository<Ranked> {
    }

    @Inject
    private RankedRepository repo;

    @BeforeEach
    public void setup() {
        repo.deleteAll();
        final Integer[] ranks = {2, null, 1, 2, null, 3, 1};
        for (int i = 0; i != ranks.length; i++) {
            final var ranked = new Ranked();
            ranked.id = i + 1;
            ranked.rank = ranks[i];
            repo.save(ranked);
        }
    }

    @Test
    public void nativeNullsAreScrolledWhereTheDatabaseSortsThem() {
        for (Sort sort : List.of(Sort.by(Sort.Order.asc("byRank")), Sort.by(Sort.Order.desc("byRank")))) {
            final var expected = repo.findAll(FilterRequest.unfiltered(), sort.and(Sort.by("byId"))).stream().map(r -> r.id).toList();

            final var forward = new ArrayList<Long>();
            ScrollPosition position = ScrollPosition.keyset();
            Window<Ranked> window;
            do {
                window = repo.findWindow(FilterRequest.unfiltered(), sort, Limit.of(2), position);
                window.forEach(r -> forward.add(r.id));
                position = window.isEmpty() ? position : window.positionAt(window.size() - 1);
            } while (window.hasNext() && forward.size() <= repo.count());
            Assertions.assertEquals(expected, forward, "scrolling forward by " + sort + " follows the database's null ordering");

            final var backward = new ArrayList<Long>();
            position = ScrollPosition.keyset().backward();
            do {
                window = repo.findWindow(FilterRequest.unfiltered(), sort, Limit.of(2), position);
                backward.addAll(0, window.stream().map(r -> r.id).toList());
                position = window.isEmpty() ? position : window.positionAt(0);
            } while (window.hasNext() && backward.size() <= repo.count());
            Assertions.assertEquals(expected, backward, "scrolling backward by " + sort + " follows the database's null ordering");
        }
    }
}
