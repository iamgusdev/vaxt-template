package com.valcub.modules.user.commands;

import com.fasterxml.jackson.databind.JsonNode;
import com.valcub.shared.port.DictionaryReadPort;

import java.util.OptionalInt;

final class UserGender {
    private UserGender() {
    }

    static OptionalInt resolve(JsonNode input, Integer previous, DictionaryReadPort dictionaries) {
        if (input == null && previous != null) {
            return OptionalInt.of(previous);
        }
        if (input != null && (!input.isIntegralNumber() || !input.canConvertToInt())) {
            return OptionalInt.empty();
        }
        int value = input == null ? 0 : input.intValue();
        if (previous != null && previous == value) {
            return OptionalInt.of(value);
        }
        return dictionaries.accepts("sys.gender", value) ? OptionalInt.of(value) : OptionalInt.empty();
    }
}
