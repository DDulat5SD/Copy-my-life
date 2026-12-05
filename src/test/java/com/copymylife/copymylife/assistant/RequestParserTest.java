package com.copymylife.copymylife.assistant;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Routine assistant: quick fill recognises a few phrases and lists exactly what it took. */
class RequestParserTest {

    @Test
    void theExampleSentenceFillsTheForm() {
        RequestParser.Parsed parsed = RequestParser.parse(
                "I wake up at 07:00, study Java, go to the gym, need lunch at 13:00 and prefer frequent breaks.");
        assertEquals("07:00", parsed.preferences().get("wake"));
        assertEquals("13:00", parsed.preferences().get("lunch"));
        assertEquals("FREQUENT", parsed.preferences().get("restFrequency"));
        assertEquals(List.of("Java Study", "Gym"), parsed.habits().stream().map(RequestParser.Habit::title).toList());
        assertEquals(ActivityKind.STUDY, parsed.habits().get(0).kind());
        assertEquals(ActivityKind.EXERCISE, parsed.habits().get(1).kind());
        assertTrue(parsed.recognised().containsAll(List.of("Wake-up 07:00", "Lunch at 13:00", "Frequent breaks")), parsed.recognised().toString());
    }

    @Test
    void lengthsTimesAndCommitmentsAreRead() {
        RequestParser.Parsed parsed = RequestParser.parse(
                "University from 9:00 to 14:00, gym at 18:00 for 45 min, study Python for 2 hours, sleep at 23:30, long focus sessions");
        assertEquals(1, parsed.commitments().size());
        assertEquals(9 * 60, parsed.commitments().get(0).start());
        assertEquals(14 * 60, parsed.commitments().get(0).end());
        RequestParser.Habit gym = parsed.habits().stream().filter(h -> h.title().equals("Gym")).findFirst().orElseThrow();
        assertEquals(18 * 60, gym.preferredTime());
        assertEquals(45, gym.minutes());
        assertEquals(120, parsed.habits().stream().filter(h -> h.title().equals("Python Study")).findFirst().orElseThrow().minutes());
        assertEquals("23:30", parsed.preferences().get("sleep"));
        assertEquals("RARE", parsed.preferences().get("restFrequency"));
    }

    @Test
    void onlyTheTimesTheSentenceGivesAreFilled() {
        RequestParser.Parsed parsed = RequestParser.parse("I wake up on average at 10:00-11:00, go to university and spend about"
                + " one hour there, prefer frequent breaks, and don't have a certain time for meals.");
        assertEquals("10:00", parsed.preferences().get("wake"), "a range gives its first time");
        assertEquals("FREQUENT", parsed.preferences().get("restFrequency"));
        for (String unsaid : List.of("sleep", "availableFrom", "availableTo", "breakfast", "lunch", "dinner")) {
            assertFalse(parsed.preferences().containsKey(unsaid), unsaid + " was not in the sentence");
        }
        assertTrue(parsed.commitments().isEmpty(), "a university visit without times is no fixed commitment");
        assertTrue(parsed.recognised().contains("Wake-up 10:00 (you wrote 10:00–11:00; the first time is used)"), parsed.recognised().toString());
        assertTrue(parsed.recognised().stream().anyMatch(line -> line.startsWith("No fixed meal times")), parsed.recognised().toString());
    }

    @Test
    void rangesAndTimesAfterMidnightAreRead() {
        RequestParser.Parsed parsed = RequestParser.parse("I usually wake up around 10 to 11, sleep at 1am, lunch 13:00–14:00");
        assertEquals("10:00", parsed.preferences().get("wake"));
        assertEquals("01:00", parsed.preferences().get("sleep"));
        assertEquals("13:00", parsed.preferences().get("lunch"));

        RequestParser.Parsed overnight = RequestParser.parse("I go to bed at 23:30-00:30");
        assertEquals("23:30", overnight.preferences().get("sleep"));
    }

    @Test
    void oneTimeIsNotTakenForAnother() {
        RequestParser.Parsed parsed = RequestParser.parse("I wake up and go to bed at 23:00");
        assertNull(parsed.preferences().get("wake"), "23:00 belongs to bed, not to waking");
        assertEquals("23:00", parsed.preferences().get("sleep"));

        RequestParser.Parsed later = RequestParser.parse("I wake up early, then lunch at 14:00");
        assertNull(later.preferences().get("wake"), "a time after a comma belongs to the next phrase");
    }

    @Test
    void unrecognisedTextGivesNothingRatherThanGuesses() {
        RequestParser.Parsed parsed = RequestParser.parse("I like the colour blue.");
        assertTrue(parsed.preferences().isEmpty() && parsed.habits().isEmpty() && parsed.recognised().isEmpty());
    }

    @Test
    void kindsAreRecognisedInThreeLanguages() {
        assertEquals(ActivityKind.MEAL, ActivityKind.recognise("Lunch break"));
        assertEquals(ActivityKind.BREAK, ActivityKind.recognise("Study break"));
        assertEquals(ActivityKind.EXERCISE, ActivityKind.recognise("Тренировка в зале"));
        assertEquals(ActivityKind.STUDY, ActivityKind.recognise("Java оқу"));
        assertEquals(ActivityKind.MEAL, ActivityKind.recognise("Түскі ас"));
        assertEquals(ActivityKind.MEAL, ActivityKind.recognise("Brunch with friends"), "\"run\" inside a word is no run");
        assertEquals(ActivityKind.OTHER, ActivityKind.recognise("Restaurant review"), "\"rest\" inside a word is no rest");
        assertEquals("lunch", ActivityKind.mealOf("Обед"));
    }
}
