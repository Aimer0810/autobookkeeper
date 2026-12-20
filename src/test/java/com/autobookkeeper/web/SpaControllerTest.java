package com.autobookkeeper.web;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SpaControllerTest {

    @Test
    void forwardsClientSideRoutesToIndex() {
        SpaController controller = new SpaController();
        assertThat(controller.forward()).isEqualTo("forward:/index.html");
    }
}
