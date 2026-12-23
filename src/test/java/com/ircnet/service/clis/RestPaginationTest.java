package com.ircnet.service.clis;

import com.ircnet.service.clis.service.impl.ChannelServiceImpl;
import com.ircnet.service.clis.web.controller.ClisRestController;
import com.ircnet.service.clis.web.datatables.DTRequest;
import com.ircnet.service.clis.web.datatables.DTResponse;
import com.ircnet.service.clis.web.dto.ChannelDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

class RestPaginationTest {
    private ClisRestController controller;
    private ClisProperties properties;

    @BeforeEach
    void setUp() {
        properties = new ClisProperties();
        properties.setCache(new ClisProperties.Cache());
        ChannelServiceImpl service = new ChannelServiceImpl(new ConcurrentHashMap<>(), properties);
        service.beginBurst();
        for (String name : new String[]{"#alpha", "#beta", "#beta2", "#secret"}) {
            service.updateOrInsert(name, 10);
            service.updateModes(name, name.equals("#secret") ? "+s" : "+");
        }
        service.completeBurst();
        controller = new ClisRestController(service, properties);
    }

    @Test
    void countsTotalAndFilteredIndependentlyOfPageSize() {
        DTResponse<ChannelDTO> response = controller.getList("#beta*", null, null, null, 0, 1, null, null);
        assertEquals(3, response.getRecordsTotal());
        assertEquals(2, response.getRecordsFiltered());
        assertEquals(1, response.getData().size());
    }

    @Test
    void handlesAnOutdatedStartAndAnOverflowingPageSize() {
        assertTrue(controller.getList(null, null, null, null, 99, 10, null, null).getData().isEmpty());
        assertEquals(2, controller.getList(null, null, null, null, 1, Integer.MAX_VALUE, null, null).getData().size());
    }

    @Test
    void rejectsNegativeIndexesAndInvertedUserRanges() {
        assertThrows(ResponseStatusException.class,
            () -> controller.getList(null, null, null, null, -1, 10, null, null));
        assertThrows(ResponseStatusException.class,
            () -> controller.getList(null, null, 20, 10, 0, 10, null, null));
    }

    @Test
    void handlesDataTablesAllRowsAndAnOptionalLimit() {
        DTRequest input = new DTRequest();
        input.setLength(-1);
        input.setDraw(7);
        DTResponse<ChannelDTO> response = controller.postList(input);
        assertEquals(7, response.getDraw());
        assertEquals(3, response.getData().size());
        properties.getRest().setMaxResults(1);
        assertEquals(1, controller.postList(input).getData().size());
        assertEquals(3, controller.postList(input).getRecordsFiltered());
    }

    @Test
    void appliesDescendingOrderWithoutASortColumn() {
        assertEquals("#beta2", controller.getList(null, null, null, null, 0, 1, null, "desc").getData().get(0).getName());
    }
}
