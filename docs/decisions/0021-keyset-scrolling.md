# 0021. Keyset scrolling is built on the sorters' own expressions

Status: accepted

## Context

Spring data's `Window<T>` is a slice addressed by a `ScrollPosition`: an offset,
or the keys of the row the window starts after. Keyset scrolling needs three
things to agree: the `ORDER BY`, the condition that skips what was already
read (`(a > :a) or (a = :a and b > :b)`), and the keys read from the boundary
row.

Spring data JPA's own keyset scrolling, behind the fluent `findBy(...).scroll`,
builds all three from the `Sort` properties as entity property paths, in
private code of `SimpleJpaRepository`. Our sorts are `@Sortable` names (0006),
resolved by the traversal engine shared with the filters: joins, join reuse and
`@FilterTraversal` overrides.

Three ways were weighed:

- Translate sorter names to their paths and delegate to spring data, as the
  fluent queries do since 30.6. Least code, but the sort joins are spring
  data's (a `@FilterTraversal` join type is not applied), orders added by a base
  specification are dropped, and the keys are entity paths.
- Reuse the public classes of `org.springframework.data.jpa.repository.query`
  (`KeysetScrollDelegate`, its `QueryStrategy`, `ScrollDelegate`) with our
  expressions. They are public for spring data's own packages, not as API, and
  changed within 4.x; and the comparison with null handling lives in a
  package-private class, so we would write the hardest part anyway.
- Write keyset scrolling ourselves on spring data's public types only
  (`Window`, `ScrollPosition`, `Limit`).

## Decision

The last one. `WhitelistFilteringRepository.findWindow([base,] filters, sort,
limit, position)` returns a `Window<T>`.

- The `ORDER BY` and the condition are built from the same expressions,
  resolved by the sorters. The id attributes are appended as tie-breaker, so
  the order is total. Null keys and `NULLS FIRST`/`NULLS LAST` are part of the
  condition; `NATIVE` is resolved to the database's own null ordering, read
  from the Hibernate dialect, so a window places nulls where `findAll` does. A
  backward position reverses the orders, nulls included, and the results.
- The keys are read by a tuple query selecting the sort expressions next to the
  entity: they are the values the database compared.
- Keys are named by sorter, plus the id attribute names: the position is a
  client contract like a sort (0006). A sorter named like an id attribute but
  bound to another path is rejected when a window is requested rather than at
  startup, so that entities that never scroll are not affected (0002).
- A position whose keys do not match the requested sort, or whose values do
  not convert to the type of the sorter's expression, is a client error (0007),
  reported as an `InvalidSortRequest` like an unknown sorter.
- Offset positions are accepted: same query, no condition.
- Keyset positions are rejected when a base specification adds its own orders,
  which the keys cannot cover, and when the sort has `JpaSort.unsafe` orders,
  whose keys would be entity paths.
- `Limit` bounds the window, as in spring data's scrolling; an unlimited one
  returns every match in a single window.

In `data-jpa-web`, a position travels as an opaque cursor: base64url of a JSON
holding the keys and direction, or the offset. One jackson serializer and
deserializer pair owns the format; a `ScrollPosition` controller parameter is
resolved from the `cursor` request parameter, initial keyset when absent; a
`Window` is written as `data`, `last` and the `next` cursor. The cursor is not
signed: a tampered one moves the client within its own filtered results, as
the base restriction and the filters apply to every request.

## Consequences

- A window and a `findAll` page with the same sort use the same joins, the same
  `@FilterTraversal` overrides and the same null ordering.
- The comparison and window code is ours, tested against our paths; spring data
  upgrades do not reach into it.
- Two keyset implementations coexist: the fluent `findBy(...).scroll` sorts by
  translated entity paths through spring data, `findWindow` is the one for
  client-facing scrolling.
- Trusted `JpaSort.unsafe` orders scroll by offset, or through the fluent
  query.
- No `previous` cursor: a window does not know where its request started, so it
  cannot tell whether one exists.
