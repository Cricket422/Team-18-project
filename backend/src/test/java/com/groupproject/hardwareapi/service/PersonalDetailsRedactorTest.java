package com.groupproject.hardwareapi.service;

import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Each kind of personal detail the automatic blanking catches, and the hardware text it must leave alone. */
@UnitTest
class PersonalDetailsRedactorTest {

    private static final List<String> SAM = List.of("Sam Smith");
    private static final List<String> SAM_EMAIL = List.of("sam.smith@example.com");

    private static String redact(String text) {
        return PersonalDetailsRedactor.redact(text, SAM, SAM_EMAIL, 5000);
    }

    @Test
    void emails_anyone_s() {
        assertThat(redact("Reply to sam.smith@example.com or my work one, s.smith@uni.ac.uk"))
                .isEqualTo("Reply to [email removed] or my work one, [email removed]");
    }

    @Test
    void theirOwnEmail_evenInCapitals() {
        assertThat(redact("SAM.SMITH@EXAMPLE.COM")).isEqualTo("[email removed]");
    }

    @Test
    void theirName_inFullAndEachPart_wholeWordsOnly_ignoringCase() {
        assertThat(redact("Hi, I'm Sam Smith. Sam here again, SMITH family laptop."))
                .isEqualTo("Hi, I'm [name removed]. [name removed] here again, [name removed] family laptop.");
        assertThat(redact("Samsung laptop, Blacksmith game")).isEqualTo("Samsung laptop, Blacksmith game");
    }

    @Test
    void shortNameParts_areLeftAlone() {
        // a 2-letter part would match too much ordinary text
        assertThat(PersonalDetailsRedactor.redact("Jo said go to the IO page", List.of("Jo Li"), List.of(), 5000))
                .isEqualTo("Jo said go to the IO page");
        assertThat(PersonalDetailsRedactor.redact("Jo Li here", List.of("Jo Li"), List.of(), 5000))
                .isEqualTo("[name removed] here");
    }

    @Test
    void phoneNumbers_ukAndInternational() {
        assertThat(redact("Call 07700 900123, +44 7700 900123 or (0141) 496-0000"))
                .isEqualTo("Call [phone removed], [phone removed] or [phone removed]");
    }

    @Test
    void ukPostcodes() {
        assertThat(redact("I live at G4 0BA, near EH12 9ZZ and sw1a1aa"))
                .isEqualTo("I live at [postcode removed], near [postcode removed] and [postcode removed]");
    }

    @Test
    void hardwareText_isLeftAlone() {
        String text = "RTX 4070 with a Ryzen 7 7800X3D on a B650 board, DDR5-6000, G3D Mark 16026, 2x16 GB, "
                + "1 TB NVMe, Windows 11 23H2, part 90MB1CH0-M0EAY0, i5-8400, model 15-dw1000na";
        assertThat(redact(text)).isEqualTo(text);
    }

    @Test
    void textThatGrowsTooLong_isShortened() {
        String result = PersonalDetailsRedactor.redact("Sam " + "x".repeat(190), SAM, List.of(), 200);
        assertThat(result).hasSize(200).startsWith("[name removed] ").endsWith("…");
    }

    @Test
    void nothingToBlank_givesTheSameText() {
        assertThat(redact("Steam says this laptop can't run it")).isEqualTo("Steam says this laptop can't run it");
        assertThat(PersonalDetailsRedactor.redact(null, SAM, SAM_EMAIL, 10)).isNull();
    }
}
