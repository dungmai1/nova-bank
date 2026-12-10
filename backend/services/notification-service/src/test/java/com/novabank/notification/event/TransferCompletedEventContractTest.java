package com.novabank.notification.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

/** The consumer record and the producer's payload are tied together by backend/contracts. */
class TransferCompletedEventContractTest {

    private static final Path FIXTURE = Path.of(
            System.getProperty("basedir", "."), "../../contracts/wallet.transfer-completed.v1.json");

    @Test
    void consumer_record_has_exactly_the_fields_of_the_shared_fixture() throws Exception {
        Set<String> fixtureKeys = new HashSet<>();
        JsonMapper.builder().build().readTree(Files.readString(FIXTURE)).propertyNames()
                .forEach(fixtureKeys::add);

        Set<String> recordFields = new HashSet<>();
        Arrays.stream(TransferCompletedEvent.class.getRecordComponents())
                .map(RecordComponent::getName).forEach(recordFields::add);

        assertThat(recordFields).isEqualTo(fixtureKeys);
    }

    @Test
    void the_fixture_deserializes_into_the_consumer_record() throws Exception {
        TransferCompletedEvent event = JsonMapper.builder().build()
                .readValue(Files.readString(FIXTURE), TransferCompletedEvent.class);

        assertThat(event.eventId()).isNotBlank();
        assertThat(event.senderUserId()).isNotBlank();
        assertThat(event.recipientUserId()).isNotBlank();
        assertThat(event.amount()).isEqualTo("25.00");
        assertThat(event.senderTransactionId()).isEqualTo("101");
        assertThat(event.fraudDecision()).isEqualTo("PASS");
    }
}
