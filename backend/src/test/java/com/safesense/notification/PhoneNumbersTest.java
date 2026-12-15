package com.safesense.notification;

import com.safesense.service.notification.PhoneNumbers;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNumbersTest {

    @Test
    void normalisesCommonIndianFormats() {
        assertThat(PhoneNumbers.toE164("98400 12345", "91")).isEqualTo("+919840012345");
        assertThat(PhoneNumbers.toE164("098400-12345", "91")).isEqualTo("+919840012345");
        assertThat(PhoneNumbers.toE164("+91 98400 12345", "91")).isEqualTo("+919840012345");
        assertThat(PhoneNumbers.toE164("919840012345", "91")).isEqualTo("+919840012345");
        assertThat(PhoneNumbers.toE164("0091 98400 12345", "91")).isEqualTo("+919840012345");
    }

    @Test
    void keepsOtherCountriesAndRejectsJunk() {
        assertThat(PhoneNumbers.toE164("+1 (415) 555-0100", "91")).isEqualTo("+14155550100");
        assertThat(PhoneNumbers.toE164("+44 20 7946 0958", "91")).isEqualTo("+442079460958");
        assertThat(PhoneNumbers.toE164("12345", "91")).isNull();
        assertThat(PhoneNumbers.toE164("   ", "91")).isNull();
        assertThat(PhoneNumbers.toE164(null, "91")).isNull();
        assertThat(PhoneNumbers.waDigits("+919840012345")).isEqualTo("919840012345");
    }
}
