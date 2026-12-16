package net.optionfactory.spring.data.jpa.web;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonRootName;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/// A jackson mixin reducing a serialized [org.springframework.data.domain.Slice] to the two
/// properties a client loading more results needs: `data`, the content of the requested slice, and
/// `last`, whether no slice follows it.
///
/// Every other bean property of the slice (number, size, sort, first flag, the pageable, ...)
/// is ignored: the client already knows which slice it asked for.
///
/// ```java
/// final var mapper = JsonMapper.builder()
///         .addMixIn(Slice.class, SliceMixin.class)
///         .addMixIn(Page.class, PageMixin.class)
///         .build();
/// ```
///
/// With it, `new SliceImpl<>(List.of("a", "b"), PageRequest.of(1, 2), true)` is written as
/// `{"data":["a","b"],"last":false}`. A [org.springframework.data.domain.Page] is a slice too:
/// registered together with [PageMixin], a page is still written as [PageMixin] describes.
///
/// The mapper must also be the one used by the http message converter for the mixin to apply to
/// controller responses. The `slice` root name is only used when the mapper wraps root values
/// (`SerializationFeature.WRAP_ROOT_VALUE`), which is off by default.
///
/// @param <T> the type of the slice elements
@JsonRootName(value = "slice")
public interface SliceMixin<T> {

    /// @return the elements of the current slice, written as `data`
    @JsonProperty("data")
    List<T> getContent();

    /// @return whether this is the last slice, written as `last`
    @JsonProperty("last")
    boolean isLast();

    /// @return the slice number, not serialized
    @JsonIgnore
    int getNumber();

    /// @return the requested slice size, not serialized
    @JsonIgnore
    int getSize();

    /// @return the number of elements on this slice, not serialized
    @JsonIgnore
    int getNumberOfElements();

    /// @return the sort, not serialized
    @JsonIgnore
    Sort getSort();

    /// @return whether this is the first slice, not serialized
    @JsonIgnore
    boolean isFirst();

    /// @return the pageable, not serialized
    @JsonIgnore
    Pageable getPageable();

    /// @return whether the slice is empty, not serialized
    @JsonIgnore
    boolean isEmpty();
}
