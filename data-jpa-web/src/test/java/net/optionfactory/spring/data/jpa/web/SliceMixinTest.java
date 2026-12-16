package net.optionfactory.spring.data.jpa.web;

import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.SliceImpl;
import org.springframework.data.domain.Sort;
import tools.jackson.databind.json.JsonMapper;

public class SliceMixinTest {

    private final JsonMapper mapper = JsonMapper.builder()
            .addMixIn(Slice.class, SliceMixin.class)
            .addMixIn(Page.class, PageMixin.class)
            .build();

    @Test
    public void aSliceIsWrittenAsItsContentAndWhetherItIsTheLast() {
        final var slice = new SliceImpl<>(List.of("a", "b"), PageRequest.of(1, 2, Sort.by("name")), true);
        Assertions.assertEquals(mapper.readTree("{\"data\":[\"a\",\"b\"],\"last\":false}"), mapper.readTree(mapper.writeValueAsString(slice)), "only the content, as data, and last are written");
    }

    @Test
    public void aPageIsStillWrittenAsItsTotalAndItsContentOnly() {
        final var page = new PageImpl<>(List.of("a", "b"), PageRequest.of(1, 2, Sort.by("name")), 10);
        Assertions.assertEquals(mapper.readTree("{\"size\":10,\"data\":[\"a\",\"b\"]}"), mapper.readTree(mapper.writeValueAsString(page)), "the page mixin wins over the slice mixin for a page");
    }
}
