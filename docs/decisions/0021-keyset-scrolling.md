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

Numeric keys are limited as filter values are, to 1000 characters and a
`BigDecimal` scale within ±1000: spring's conversion to an integral type and
some databases expand a value such as `1e100000000` to all its digits, which
takes minutes or hundreds of megabytes.

In `data-jpa-web`, a position travels as a cursor in the `cursor` request
parameter.

- The format is ours: a json object holding the keys by name and the direction
  (`{"k":{"byName":"ada","id":7},"d":"F"}`), or the offset (`{"o":41}`). Key
  values are plain json: numbers, booleans and strings, enums by name,
  `java.time` values and UUIDs as their ISO text, `java.util.Date` as an ISO
  instant. `findWindow` converts them back to the sorted types, so the format
  does not depend on the application's jackson configuration.
- How those bytes become the text of the cursor is a `CursorEnvelope`, which
  the application passes explicitly; there is no default. `CursorEnvelope.plain()`
  writes them as base64url, readable and editable by the client. An envelope
  that encrypts and authenticates, such as one over json-message-authentication,
  makes the cursor opaque. The library depends on no cryptography.
- A `ScrollPosition` controller parameter is resolved from `cursor`, as the
  initial keyset position when absent. A cursor that is malformed, or that the
  envelope rejects (altered, expired), is an `InvalidSortRequest` naming the
  parameter, answered `400` (0007).
- A `Window` is written as `data`, `last` and, while a window follows, the
  `next` cursor.

What a cursor exposes decides the envelope. A readable cursor shows the sort
values of the last row of each window and the id appended as tie-breaker. An
editable cursor is a range filter on the sorted fields: a client writing
`{"k":{"byScore":500,"id":0},"d":"F"}` learns which of its rows score above 500,
and narrowing the value finds each score. Both matter only for sorters on fields
the client does not see otherwise, and for ids kept private; rows outside the
base restriction and the filters stay out of reach either way. Signing alone
was set aside: it stops the editing but leaves those values readable.
Encrypting with AES-GCM under random nonces was set aside too: a key must be
replaced after 2^32 cursors.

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
  cannot tell whether one exists. A client going back reuses the cursors it
  was given.
- With `CursorEnvelope.plain()`, a sorter exposed to a client must be on a field
  that client may see, and the ids are visible in the cursors.
- An envelope with keys or a validity invalidates the cursors in circulation
  when the keys change or the validity runs out: the client gets a `400` and
  starts over from the first window.
