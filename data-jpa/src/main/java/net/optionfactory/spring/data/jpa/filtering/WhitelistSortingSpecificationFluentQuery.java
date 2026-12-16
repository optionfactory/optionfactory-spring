package net.optionfactory.spring.data.jpa.filtering;

import java.util.Collection;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Window;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor.SpecificationFluentQuery;

/// The fluent query handed out by [JpaWhitelistFilteringRepositoryBase#findBy(Specification, java.util.function.Function)]:
/// every [Sort], given directly or within a [Pageable], is by whitelisted sorter names and is
/// translated to entity property paths before spring data, which sorts by entity properties, sees
/// it.
///
/// @param <T> the type of the results
final class WhitelistSortingSpecificationFluentQuery<T> implements SpecificationFluentQuery<T> {

    private final SpecificationFluentQuery<T> delegate;
    private final UnaryOperator<Sort> entityProperties;

    WhitelistSortingSpecificationFluentQuery(SpecificationFluentQuery<T> delegate, UnaryOperator<Sort> entityProperties) {
        this.delegate = delegate;
        this.entityProperties = entityProperties;
    }

    @Override
    public SpecificationFluentQuery<T> sortBy(Sort sort) {
        return new WhitelistSortingSpecificationFluentQuery<>(delegate.sortBy(entityProperties.apply(sort)), entityProperties);
    }

    @Override
    public SpecificationFluentQuery<T> limit(int limit) {
        return new WhitelistSortingSpecificationFluentQuery<>(delegate.limit(limit), entityProperties);
    }

    @Override
    public <R> SpecificationFluentQuery<R> as(Class<R> resultType) {
        return new WhitelistSortingSpecificationFluentQuery<>(delegate.as(resultType), entityProperties);
    }

    @Override
    public SpecificationFluentQuery<T> project(Collection<String> properties) {
        return new WhitelistSortingSpecificationFluentQuery<>(delegate.project(properties), entityProperties);
    }

    @Override
    public @Nullable T oneValue() {
        return delegate.oneValue();
    }

    @Override
    public @Nullable T firstValue() {
        return delegate.firstValue();
    }

    @Override
    public List<T> all() {
        return delegate.all();
    }

    @Override
    public Window<T> scroll(ScrollPosition scrollPosition) {
        return delegate.scroll(scrollPosition);
    }

    @Override
    public Page<T> page(Pageable pageable) {
        return delegate.page(byEntityProperties(pageable));
    }

    @Override
    public Page<T> page(Pageable pageable, Specification<?> countSpec) {
        return delegate.page(byEntityProperties(pageable), countSpec);
    }

    @Override
    public Slice<T> slice(Pageable pageable) {
        return delegate.slice(byEntityProperties(pageable));
    }

    @Override
    public Stream<T> stream() {
        return delegate.stream();
    }

    @Override
    public long count() {
        return delegate.count();
    }

    @Override
    public boolean exists() {
        return delegate.exists();
    }

    private Pageable byEntityProperties(Pageable pageable) {
        final Sort sort = entityProperties.apply(pageable.getSort());
        return pageable.isPaged() ? PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort) : Pageable.unpaged(sort);
    }
}
