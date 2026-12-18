package net.optionfactory.spring.data.jpa.filtering;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Nulls;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Selection;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import net.optionfactory.spring.data.jpa.filtering.filters.spi.Filters.Traversal;
import net.optionfactory.spring.data.jpa.filtering.filters.spi.InvalidSortRequest;
import net.optionfactory.spring.data.jpa.filtering.filters.spi.Sorters;
import org.hibernate.dialect.NullOrdering;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.KeysetScrollPosition;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Window;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.ClassUtils;
import org.springframework.util.NumberUtils;

/// Keyset scrolling over the whitelisted sorters (decision 0021).
///
/// The `ORDER BY`, the condition skipping the rows already read and the keys handed to the next
/// position are built from the same sorter expressions, with the id attributes appended as
/// tie-breaker so that the order is total. The keys are read by selecting those expressions next
/// to the entity: they are the values the database compared.
///
/// `NATIVE` null handling is resolved to the database's own null ordering, so that a window places
/// nulls where `findAll` does, and the condition knows on which side of a null key the next rows
/// are. A backward position reverses every order, nulls included, and the results.
///
/// @param <T> the entity type
final class KeysetWindowQuery<T> {

    private final EntityManager entityManager;
    private final Class<T> domainClass;
    private final Map<String, Traversal> allowedSorters;
    private final List<String> idAttributeNames;
    private final NullOrdering nullOrdering;

    KeysetWindowQuery(EntityManager entityManager, Class<T> domainClass, Map<String, Traversal> allowedSorters, List<String> idAttributeNames, NullOrdering nullOrdering) {
        this.entityManager = entityManager;
        this.domainClass = domainClass;
        this.allowedSorters = allowedSorters;
        this.idAttributeNames = idAttributeNames;
        this.nullOrdering = nullOrdering;
    }

    Window<T> window(Specification<T> spec, Sort sort, Limit limit, KeysetScrollPosition position) {
        final CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        final CriteriaQuery<Tuple> query = cb.createTupleQuery();
        final Root<T> root = query.from(domainClass);
        final Predicate restriction = spec.toPredicate(root, query, cb);
        if (!query.getOrderList().isEmpty()) {
            throw new IllegalArgumentException("keyset scrolling cannot cover the orders added by the base specification: scroll by offset instead");
        }
        final List<Key> keys = keys(root, cb, sort);
        final List<Key> directed = position.scrollsForward() ? keys : keys.stream().map(Key::reversed).toList();
        final var conditions = new ArrayList<Predicate>();
        if (restriction != null) {
            conditions.add(restriction);
        }
        if (!position.isInitial()) {
            conditions.add(after(cb, directed, values(keys, position)));
        }
        query.where(conditions.toArray(Predicate[]::new));
        query.orderBy(directed.stream().map(key -> key.order(cb)).toList());
        query.multiselect(Stream.concat(Stream.<Selection<?>>of(root), keys.stream().map(Key::expression)).toList());

        final var typed = entityManager.createQuery(query);
        if (limit.isLimited()) {
            typed.setMaxResults(limit.max() + 1);
        }
        final List<Tuple> fetched = typed.getResultList();
        final boolean hasNext = limit.isLimited() && fetched.size() > limit.max();
        final List<Tuple> rows = new ArrayList<>(hasNext ? fetched.subList(0, limit.max()) : fetched);
        if (position.scrollsBackward()) {
            Collections.reverse(rows);
        }
        final List<T> content = rows.stream().map(row -> row.get(0, domainClass)).toList();
        return Window.from(content, i -> ScrollPosition.of(keysOf(rows.get(i), keys), position.getDirection()), hasNext);
    }

    private List<Key> keys(Root<T> root, CriteriaBuilder cb, Sort sort) {
        final var keys = new ArrayList<Key>();
        final var names = new HashSet<String>();
        for (Sort.Order order : sort) {
            if (order instanceof JpaSort.JpaOrder jpaOrder && jpaOrder.isUnsafe()) {
                throw new IllegalArgumentException(String.format("keyset scrolling does not accept JpaSort.unsafe orders, as their keys would be entity paths, got %s: scroll by offset instead", order.getProperty()));
            }
            if (!names.add(order.getProperty())) {
                throw new InvalidSortRequest(order.getProperty(), domainClass, "requested more than once");
            }
            final boolean nullsFirst = switch (order.getNullHandling()) {
                case NULLS_FIRST ->
                    true;
                case NULLS_LAST ->
                    false;
                case NATIVE ->
                    nativeNullsFirst(order.isAscending());
            };
            keys.add(new Key(order.getProperty(), Sorters.expression(root, cb, order, allowedSorters), order.isAscending(), nullsFirst));
        }
        for (String id : idAttributeNames) {
            if (names.contains(id)) {
                final Traversal sorter = allowedSorters.get(id);
                if (sorter.steps().isEmpty() && sorter.leaf().equals(id)) {
                    continue;
                }
                throw new IllegalStateException(String.format("sorter %s of %s hides the id attribute of the same name, which keyset scrolling appends as tie-breaker", id, domainClass.getSimpleName()));
            }
            keys.add(new Key(id, root.get(id), true, nativeNullsFirst(true)));
        }
        return keys;
    }

    private boolean nativeNullsFirst(boolean ascending) {
        return switch (nullOrdering) {
            case SMALLEST ->
                ascending;
            case GREATEST ->
                !ascending;
            case FIRST ->
                true;
            case LAST ->
                false;
        };
    }

    private List<@Nullable Object> values(List<Key> keys, KeysetScrollPosition position) {
        final Map<String, Object> requested = position.getKeys();
        for (String name : requested.keySet()) {
            if (keys.stream().noneMatch(key -> key.name().equals(name))) {
                throw new InvalidSortRequest(name, domainClass, "key of the scroll position is not part of the requested sort");
            }
        }
        final var values = new ArrayList<@Nullable Object>();
        for (Key key : keys) {
            if (!requested.containsKey(key.name())) {
                throw new InvalidSortRequest(key.name(), domainClass, "missing from the scroll position");
            }
            values.add(converted(key.name(), requested.get(key.name()), key.expression().getJavaType()));
        }
        return values;
    }

    /// Keys of a position created by a window are already typed; keys of a position decoded from a
    /// client's cursor are JSON scalars: strings, numbers and booleans. A `java.util.Date` travels as
    /// an ISO instant, read back as a `Timestamp` so that a timestamp's fraction of a millisecond is
    /// kept.
    ///
    /// A `BigDecimal` key has a scale within ±1000 and a numeric key given as text is at most 1000
    /// characters long, as filter values are: spring's conversion of a `BigDecimal` to an integral
    /// type expands it to all its digits before checking the range, and a value such as
    /// `1e100000000` expands to millions of digits there or wherever it is bound as a parameter.
    @SuppressWarnings({"unchecked", "rawtypes"})
    private @Nullable Object converted(String name, @Nullable Object value, Class<?> type) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal decimal && Math.abs(decimal.scale()) > 1000) {
            throw new InvalidSortRequest(name, domainClass, String.format("the scale of key value '%s' exceeds the limit of ±1000", value));
        }
        final Class<?> target = ClassUtils.resolvePrimitiveIfNecessary(type);
        if (target.isInstance(value)) {
            return value;
        }
        try {
            if (value instanceof Number number && Number.class.isAssignableFrom(target)) {
                return NumberUtils.convertNumberToTargetClass(number, (Class<? extends Number>) target);
            }
            if (value instanceof String text) {
                if (Number.class.isAssignableFrom(target)) {
                    if (text.length() > 1000) {
                        throw new InvalidSortRequest(name, domainClass, String.format("a key value of %d characters exceeds the limit of 1000", text.length()));
                    }
                    return converted(name, NumberUtils.parseNumber(text, (Class<? extends Number>) target), type);
                }
                if (target.isEnum()) {
                    return Enum.valueOf((Class<? extends Enum>) target, text);
                }
                if (target == Instant.class) {
                    return Instant.parse(text);
                }
                if (target == java.util.Date.class || target == Timestamp.class) {
                    return Timestamp.from(Instant.parse(text));
                }
                if (target == java.sql.Date.class) {
                    return new java.sql.Date(Instant.parse(text).toEpochMilli());
                }
                if (target == LocalDate.class) {
                    return LocalDate.parse(text);
                }
                if (target == LocalDateTime.class) {
                    return LocalDateTime.parse(text);
                }
                if (target == LocalTime.class) {
                    return LocalTime.parse(text);
                }
                if (target == OffsetDateTime.class) {
                    return OffsetDateTime.parse(text);
                }
                if (target == ZonedDateTime.class) {
                    return ZonedDateTime.parse(text);
                }
                if (target == UUID.class) {
                    return UUID.fromString(text);
                }
            }
        } catch (InvalidSortRequest ex) {
            throw ex;
        } catch (IllegalArgumentException | DateTimeException ex) {
            throw new InvalidSortRequest(name, domainClass, String.format("cannot convert key value '%s' to %s: %s", value, target.getSimpleName(), ex.getMessage()));
        }
        throw new InvalidSortRequest(name, domainClass, String.format("cannot convert key value '%s' to %s", value, target.getSimpleName()));
    }

    private static Predicate after(CriteriaBuilder cb, List<Key> keys, List<@Nullable Object> values) {
        final var alternatives = new ArrayList<Predicate>();
        for (int i = 0; i != keys.size(); i++) {
            final var conjuncts = new ArrayList<Predicate>();
            for (int j = 0; j != i; j++) {
                final var value = values.get(j);
                conjuncts.add(value == null ? cb.isNull(keys.get(j).expression()) : cb.equal(keys.get(j).expression(), value));
            }
            conjuncts.add(keys.get(i).beyond(cb, values.get(i)));
            alternatives.add(cb.and(conjuncts.toArray(Predicate[]::new)));
        }
        return cb.or(alternatives.toArray(Predicate[]::new));
    }

    private static Map<String, @Nullable Object> keysOf(Tuple row, List<Key> keys) {
        final var values = new LinkedHashMap<String, @Nullable Object>();
        for (int i = 0; i != keys.size(); i++) {
            values.put(keys.get(i).name(), row.get(i + 1));
        }
        return values;
    }

    private record Key(String name, Expression<?> expression, boolean ascending, boolean nullsFirst) {

        Key reversed() {
            return new Key(name, expression, !ascending, !nullsFirst);
        }

        Order order(CriteriaBuilder cb) {
            final Nulls nulls = nullsFirst ? Nulls.FIRST : Nulls.LAST;
            return ascending ? cb.asc(expression, nulls) : cb.desc(expression, nulls);
        }

        /// The rows that come after `value` on this key. With nulls first, every non-null row comes
        /// after a null value; with nulls last, none does, and the rows tying on the null value are
        /// reached through the following keys.
        @SuppressWarnings({"unchecked", "rawtypes"})
        Predicate beyond(CriteriaBuilder cb, @Nullable Object value) {
            if (value == null) {
                return nullsFirst ? cb.isNotNull(expression) : cb.disjunction();
            }
            final Expression<Comparable> comparable = (Expression<Comparable>) expression;
            final Predicate compared = ascending ? cb.greaterThan(comparable, (Comparable) value) : cb.lessThan(comparable, (Comparable) value);
            return nullsFirst ? compared : cb.or(compared, cb.isNull(expression));
        }
    }
}
