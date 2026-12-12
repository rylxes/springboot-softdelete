package com.github.rylxes.softdelete.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = TestApplication.class, properties = {
        "management.endpoints.web.exposure.include=softdelete",
        "spring.datasource.url=jdbc:h2:mem:actuator;DB_CLOSE_DELAY=-1"})
@AutoConfigureMockMvc
class ActuatorTest {

    @Autowired MockMvc mvc;
    @Autowired CustomerRepository customers;
    @Autowired CustomerNoteRepository notes;

    @Test
    void endpointReportsEntitiesAndOrphans() throws Exception {
        Customer c = customers.save(new Customer("c"));
        CustomerNote n = new CustomerNote("n");
        n.setCustomer(c);
        notes.save(n);
        customers.softDelete(c);

        mvc.perform(get("/actuator/softdelete"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entities[?(@.entity == 'Customer')].trashed", hasItem(1)))
                .andExpect(jsonPath("$.entities[?(@.entity == 'Gadget')].enabled", hasItem(false)))
                .andExpect(jsonPath("$.entities[?(@.entity == 'Track')].retention", hasItem("never")))
                .andExpect(jsonPath("$.relations[?(@.relation == 'CustomerNote.customer -> Customer')].activeChildrenOfTrashedParent", hasItem(1)))
                .andExpect(jsonPath("$.relations[?(@.relation == 'CustomerNote.customer -> Customer')].action", hasItem("SAFE")))
                .andExpect(jsonPath("$.relations[?(@.relation == 'Product.category -> Category')].declared", hasItem(true)));
    }
}
