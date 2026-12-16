package net.optionfactory.spring.data.jpa.filtering.filters.spi;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Nulls;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.metamodel.EntityType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.optionfactory.spring.data.jpa.filtering.filters.Match;
import net.optionfactory.spring.data.jpa.filtering.filters.spi.Filters.Traversal;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.data.jpa.repository.query.QueryUtils;

/// Utility methods for evaluating whitelisted sorter traversals and validating sort runtime requests.
///
/// Sorters resolve their paths through the same [Filters#traversal] engine as filters, so a path
/// crossing an association is navigated with the very same joins (and honours the same
/// [net.optionfactory.spring.data.jpa.filtering.filters.FilterTraversal] overrides), letting a
/// filter and a sorter on the same path share one join.
public class Sorters {

    /// Resolves a whitelisted sorter path against the entity metamodel.
    ///
    /// Unlike a filter, a sorter cannot fold a collection into an `EXISTS` subquery: an `ORDER BY`
    /// has to name an expression of the selected row, so a plural hop could only be rendered as a
    /// join from the root, multiplying rows. The row multiplication then silently corrupts
    /// pagination, as the `LIMIT` counts joined rows while the count query counts entities: pages
    /// come back short, some entities repeat across pages and others never appear at all. Such
    /// paths are therefore rejected here, when the repository is built, rather than producing
    /// wrong pages at request time.
    ///
    /// @param entity the JPA root metamodel descriptor
    /// @param sorterName the identifier of the sorter being evaluated
    /// @param path the raw dot-separated target path
    /// @return the resolved graph traversal
    /// @throws InvalidSortConfiguration when the path does not resolve, or crosses a collection
    public static Traversal traversal(EntityType<?> entity, String sorterName, String path) {
        final Traversal traversal;
        try {
            traversal = Filters.traversal(entity, sorterName, path, Match.ANY);
        } catch (IllegalArgumentException ex) {
            throw new InvalidSortConfiguration(sorterName, entity, String.format("cannot resolve path %s: %s", path, ex.getMessage()));
        }
        if (traversal.group() != null) {
            throw new InvalidSortConfiguration(sorterName, entity, String.format("path %s crosses a collection: sorting on a plural attribute multiplies rows, breaking pagination", path));
        }
        return traversal;
    }

    /// @param root the query root
    /// @param builder the criteria builder
    /// @param requested the requested sort, by sorter name
    /// @param allowed the whitelisted sorters, by name
    /// @return the query orders, in the requested sequence; empty for an unsorted request
    /// @throws InvalidSortRequest when a requested sorter is not whitelisted
    public static List<Order> orders(Root<?> root, CriteriaBuilder builder, Sort requested, Map<String, Traversal> allowed) {
        final var orders = new ArrayList<Order>();
        for (Sort.Order order : requested) {
            orders.add(order(root, builder, order, allowed));
        }
        return orders;
    }

    /// Rewrites each sorter name of `requested` into the entity property path of its sorter, for the
    /// queries spring data builds itself, which sort by entity properties: the fluent `findBy`
    /// queries. Direction, null handling and ignore-case are kept; orders made with
    /// [JpaSort#unsafe] are kept as they are.
    ///
    /// @param requested the requested sort, by sorter name
    /// @param root the entity type, for the rejection message
    /// @param allowed the whitelisted sorters, by name
    /// @return the same sort, by entity property path
    /// @throws InvalidSortRequest when a requested sorter is not whitelisted
    public static Sort entityProperties(Sort requested, Class<?> root, Map<String, Traversal> allowed) {
        final var orders = new ArrayList<Sort.Order>();
        for (Sort.Order order : requested) {
            if (order instanceof JpaSort.JpaOrder jpaOrder && jpaOrder.isUnsafe()) {
                orders.add(order);
                continue;
            }
            final Traversal traversal = allowed.get(order.getProperty());
            if (traversal == null) {
                throw new InvalidSortRequest(order.getProperty(), root, "sorter not configured in root object");
            }
            final var path = Stream.concat(traversal.steps().stream().map(Filters.Step::name), Stream.of(traversal.leaf()))
                    .collect(Collectors.joining("."));
            orders.add(order.withProperty(path));
        }
        return Sort.by(orders);
    }

    /// Translates one requested order, honouring its direction and null handling, and its
    /// ignore-case flag when the sorted property is a `String` (lower-casing it); the flag is
    /// ignored on other types. An order made with [JpaSort#unsafe] is trusted server-side code, not
    /// a client request: it is not checked against the whitelist and is resolved by spring data as
    /// an entity property path or expression.
    ///
    /// @param root the query root
    /// @param builder the criteria builder
    /// @param requested the requested order, by sorter name
    /// @param allowed the whitelisted sorters, by name
    /// @return the query order
    /// @throws InvalidSortRequest when the sorter is not whitelisted
    public static Order order(Root<?> root, CriteriaBuilder builder, Sort.Order requested, Map<String, Traversal> allowed) {
        if (requested instanceof JpaSort.JpaOrder jpaOrder && jpaOrder.isUnsafe()) {
            return QueryUtils.toOrders(Sort.by(requested), root, builder).getFirst();
        }
        final Expression<?> expression = expression(root, builder, requested, allowed);
        final Nulls nulls = nulls(requested.getNullHandling());
        return requested.isAscending() ? builder.asc(expression, nulls) : builder.desc(expression, nulls);
    }

    /// The expression a whitelisted sorter sorts by: its path, lower-cased when the order ignores
    /// case and the path is a `String`.
    ///
    /// @param root the query root
    /// @param builder the criteria builder
    /// @param requested the requested order, by sorter name
    /// @param allowed the whitelisted sorters, by name
    /// @return the sorted expression
    /// @throws InvalidSortRequest when the sorter is not whitelisted
    @SuppressWarnings("unchecked")
    public static Expression<?> expression(Root<?> root, CriteriaBuilder builder, Sort.Order requested, Map<String, Traversal> allowed) {
        final String name = requested.getProperty();
        final Traversal traversal = allowed.get(name);
        if (traversal == null) {
            throw new InvalidSortRequest(name, root.getJavaType(), "sorter not configured in root object");
        }
        final Path<?> path = Filters.path(root, name, traversal);
        return requested.isIgnoreCase() && String.class.equals(path.getJavaType())
                ? builder.lower((Expression<String>) path)
                : path;
    }

    private static Nulls nulls(Sort.NullHandling nullHandling) {
        return switch (nullHandling) {
            case NATIVE ->
                Nulls.NONE;
            case NULLS_FIRST ->
                Nulls.FIRST;
            case NULLS_LAST ->
                Nulls.LAST;
        };
    }
}
