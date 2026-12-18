package net.optionfactory.spring.data.jpa.filtering.h2;

import jakarta.inject.Inject;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.optionfactory.spring.data.jpa.filtering.FilterRequest;
import net.optionfactory.spring.data.jpa.filtering.WhitelistFilteringRepository;
import net.optionfactory.spring.data.jpa.filtering.filters.Sortable;
import net.optionfactory.spring.data.jpa.filtering.filters.TextCompare;
import net.optionfactory.spring.data.jpa.filtering.filters.spi.InvalidSortRequest;
import net.optionfactory.spring.data.jpa.test.TransactionalPhases;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.data.domain.KeysetScrollPosition;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Window;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig(HibernateOnH2TestConfig.class)
@TransactionalPhases
public class WindowTest {

    @Entity
    public static class WindowedKeeper {

        @Id
        public long id;
        public String name;
    }

    public enum Size {
        SMALL, LARGE
    }

    @Entity
    @TextCompare(name = "byKind", path = "kind")
    @Sortable(name = "byRank", path = "rank")
    @Sortable(name = "byKeeper", path = "keeper.name")
    @Sortable(name = "byWeight", path = "weight")
    @Sortable(name = "bySize", path = "size")
    @Sortable(name = "byBorn", path = "born")
    @Sortable(name = "byAdopted", path = "adopted")
    @Sortable(name = "byChip", path = "chip")
    @Sortable(name = "byRegistered", path = "registered")
    @Sortable(name = "byId", path = "id")
    public static class WindowedAnimal {

        @Id
        public long id;
        public String kind;
        public Integer rank;
        public BigDecimal weight;
        public Size size;
        public Instant born;
        public LocalDate adopted;
        public UUID chip;
        public Date registered;
        @ManyToOne
        public WindowedKeeper keeper;
    }

    public interface WindowedAnimalRepository extends JpaRepository<WindowedAnimal, Long>, WhitelistFilteringRepository<WindowedAnimal> {
    }

    public interface WindowedKeeperRepository extends JpaRepository<WindowedKeeper, Long> {
    }

    @Inject
    private WindowedAnimalRepository animals;
    @Inject
    private WindowedKeeperRepository keepers;

    private final FilterRequest cats = FilterRequest.builder().text("byKind", f -> f.eq("cat")).build();

    @BeforeEach
    public void setup() {
        animals.deleteAll();
        keepers.deleteAll();
        final var anna = keepers.save(keeper(1, "anna"));
        final var bruno = keepers.save(keeper(2, "bruno"));
        animals.saveAll(List.of(
                animal(1, "cat", 2, anna),
                animal(2, "cat", null, bruno),
                animal(3, "dog", 1, anna),
                animal(4, "cat", 1, null),
                animal(5, "cat", 2, bruno),
                animal(6, "cat", null, anna),
                animal(7, "cat", 3, bruno),
                animal(8, "cat", 1, anna)
        ));
    }

    @Test
    public void scrollingForwardVisitsTheMatchesInFindAllOrder() {
        final List<Sort> sorts = List.of(
                Sort.by(Sort.Order.asc("byRank")),
                Sort.by(Sort.Order.desc("byRank")),
                Sort.by(Sort.Order.desc("byRank").nullsFirst()),
                Sort.by(Sort.Order.asc("byRank").nullsLast()),
                Sort.by(Sort.Order.asc("byKeeper"), Sort.Order.desc("byRank").nullsLast())
        );
        for (Sort sort : sorts) {
            final var scrolled = new ArrayList<Long>();
            ScrollPosition position = ScrollPosition.keyset();
            Window<WindowedAnimal> window;
            do {
                window = animals.findWindow(cats, sort, Limit.of(2), position);
                window.forEach(a -> scrolled.add(a.id));
                position = window.isEmpty() ? position : window.positionAt(window.size() - 1);
            } while (window.hasNext() && scrolled.size() <= animals.count());
            final var expected = animals.findAll(cats, sort.and(Sort.by("byId"))).stream().map(a -> a.id).toList();
            Assertions.assertEquals(expected, scrolled, "scrolling by " + sort + " visits every cat once, in findAll order with the id as tie-breaker");
        }
    }

    @Test
    public void scrollingBackwardFromTheEndVisitsTheMatchesInFindAllOrder() {
        final Sort sort = Sort.by(Sort.Order.asc("byKeeper"), Sort.Order.asc("byRank"));
        final var scrolled = new ArrayList<Long>();
        ScrollPosition position = ScrollPosition.keyset().backward();
        Window<WindowedAnimal> window;
        do {
            window = animals.findWindow(cats, sort, Limit.of(2), position);
            scrolled.addAll(0, window.stream().map(a -> a.id).toList());
            position = window.isEmpty() ? position : window.positionAt(0);
        } while (window.hasNext() && scrolled.size() <= animals.count());
        final var expected = animals.findAll(cats, sort.and(Sort.by("byId"))).stream().map(a -> a.id).toList();
        Assertions.assertEquals(expected, scrolled, "scrolling backward from the end visits every cat once, each window in findAll order");
    }

    @Test
    public void scrollingByOffsetVisitsTheMatchesInFindAllOrder() {
        final Sort sort = Sort.by("byRank", "byId");
        final var scrolled = new ArrayList<Long>();
        ScrollPosition position = ScrollPosition.offset();
        Window<WindowedAnimal> window;
        do {
            window = animals.findWindow(cats, sort, Limit.of(4), position);
            window.forEach(a -> scrolled.add(a.id));
            position = window.isEmpty() ? position : window.positionAt(window.size() - 1);
        } while (window.hasNext() && scrolled.size() <= animals.count());
        Assertions.assertEquals(animals.findAll(cats, sort).stream().map(a -> a.id).toList(), scrolled, "scrolling by offset visits every cat once, in findAll order");
    }

    @Test
    public void keysDecodedFromAClientAreConvertedToTheSortedTypes() {
        final Sort sort = Sort.by(Sort.Order.asc("byKeeper"), Sort.Order.desc("byRank"));
        final var first = animals.findWindow(cats, sort, Limit.of(2), ScrollPosition.keyset());
        final var typed = (KeysetScrollPosition) first.positionAt(1);
        final var decoded = new LinkedHashMap<String, Object>(typed.getKeys());
        decoded.put("id", Math.toIntExact((Long) typed.getKeys().get("id")));
        final var fromTyped = animals.findWindow(cats, sort, Limit.of(2), typed).stream().map(a -> a.id).toList();
        final var fromDecoded = animals.findWindow(cats, sort, Limit.of(2), ScrollPosition.forward(decoded)).stream().map(a -> a.id).toList();
        Assertions.assertEquals(fromTyped, fromDecoded, "an integer key for a long id continues from the same row");
    }

    @Test
    public void keysInTheFormOfACursorContinueFromTheSameRow() {
        final List<Sort> sorts = List.of(
                Sort.by("bySize", "byBorn"),
                Sort.by(Sort.Order.desc("byAdopted")),
                Sort.by("byChip"),
                Sort.by("byWeight"),
                Sort.by("byRegistered")
        );
        for (Sort sort : sorts) {
            final var scrolled = new ArrayList<Long>();
            ScrollPosition position = ScrollPosition.keyset();
            Window<WindowedAnimal> window;
            do {
                window = animals.findWindow(cats, sort, Limit.of(2), position);
                window.forEach(a -> scrolled.add(a.id));
                if (!window.isEmpty()) {
                    final var plain = new LinkedHashMap<String, Object>();
                    ((KeysetScrollPosition) window.positionAt(window.size() - 1)).getKeys().forEach((name, value) -> plain.put(name, switch (value) {
                        case null -> null;
                        case Long id -> Math.toIntExact(id);
                        case Number number -> number;
                        case Enum<?> constant -> constant.name();
                        case Timestamp timestamp -> timestamp.toInstant().toString();
                        default -> value.toString();
                    }));
                    position = ScrollPosition.forward(plain);
                }
            } while (window.hasNext() && scrolled.size() <= animals.count());
            final var expected = animals.findAll(cats, sort.and(Sort.by("byId"))).stream().map(a -> a.id).toList();
            Assertions.assertEquals(expected, scrolled, "keys written as a cursor writes them scroll by " + sort + " as typed keys do");
        }
    }

    @Test
    public void keysSpanningThousandsOfDigitsAreRejected() {
        final Sort sort = Sort.by("byWeight");
        Assertions.assertDoesNotThrow(() -> animals.findWindow(cats, sort, Limit.of(2), ScrollPosition.forward(Map.of("byWeight", new BigDecimal("1e1000"), "id", 1L))), "a scale within the limit is accepted");
        final var tooLarge = Assertions.assertThrows(InvalidDataAccessApiUsageException.class, () -> animals.findWindow(cats, sort, Limit.of(2), ScrollPosition.forward(Map.of("byWeight", new BigDecimal("1e1001"), "id", 1L))), "a scale beyond the limit is rejected");
        Assertions.assertInstanceOf(InvalidSortRequest.class, tooLarge.getCause(), "the oversized decimal is an InvalidSortRequest");
        final var tooLong = Assertions.assertThrows(InvalidDataAccessApiUsageException.class, () -> animals.findWindow(cats, sort, Limit.of(2), ScrollPosition.forward(Map.of("byWeight", "9".repeat(1001), "id", 1L))), "a numeric key longer than the limit is rejected");
        Assertions.assertInstanceOf(InvalidSortRequest.class, tooLong.getCause(), "the overlong number is an InvalidSortRequest");
    }

    @Test
    public void aPositionOfAnotherSortIsRejected() {
        final var byRank = animals.findWindow(cats, Sort.by("byRank"), Limit.of(2), ScrollPosition.keyset()).positionAt(1);
        final var thrown = Assertions.assertThrows(InvalidDataAccessApiUsageException.class, () -> animals.findWindow(cats, Sort.by("byKeeper"), Limit.of(2), byRank), "spring wraps the rejection of a mismatched position");
        final var rejected = Assertions.assertInstanceOf(InvalidSortRequest.class, thrown.getCause(), "the cause is the InvalidSortRequest");
        Assertions.assertEquals("byRank", rejected.sorter, "the rejection names the key that is not part of the sort");
    }

    private static WindowedKeeper keeper(long id, String name) {
        final var keeper = new WindowedKeeper();
        keeper.id = id;
        keeper.name = name;
        return keeper;
    }

    private static WindowedAnimal animal(long id, String kind, Integer rank, WindowedKeeper keeper) {
        final var animal = new WindowedAnimal();
        animal.id = id;
        animal.kind = kind;
        animal.rank = rank;
        animal.keeper = keeper;
        animal.weight = new BigDecimal("1.25").multiply(BigDecimal.valueOf(id % 3));
        animal.size = id % 2 == 0 ? Size.LARGE : Size.SMALL;
        animal.born = Instant.parse("2020-01-01T00:00:00.123456Z").plusSeconds(id % 3 * 3600);
        animal.adopted = LocalDate.of(2024, 1, 1).plusDays(id % 4);
        animal.chip = UUID.nameUUIDFromBytes(new byte[]{(byte) id});
        animal.registered = Timestamp.from(Instant.parse("2020-01-01T00:00:00.123456Z").plusSeconds(id % 3));
        return animal;
    }
}
