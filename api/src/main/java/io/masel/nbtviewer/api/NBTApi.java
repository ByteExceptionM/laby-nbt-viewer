package io.masel.nbtviewer.api;

import com.google.gson.*;
import net.labymod.api.component.data.DataComponentContainer;
import net.labymod.api.component.data.DataComponentKey;
import net.labymod.api.nbt.tags.NBTTagCompound;
import net.labymod.api.nbt.tags.NBTTagList;
import net.labymod.api.nbt.tags.NBTTagNumber;
import net.labymod.api.nbt.tags.NBTTagString;
import net.labymod.api.util.logging.Logging;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public class NBTApi {

    private static final Logging LOGGER = Logging.getLogger();

    protected final Gson gson = new GsonBuilder()
            .serializeNulls()
            .disableHtmlEscaping()
            .setPrettyPrinting()
            .create();

    /**
     * Pretty print the data components of an ItemStack
     *
     * @param components The data components of the ItemStack
     * @return The pretty printed data components of the ItemStack
     */
    public String prettyPrint(DataComponentContainer components) {
        JsonObject jsonObject = new JsonObject();

        List<DataComponentKey> dataComponentKeys = new ArrayList<>(components.keySet());
        dataComponentKeys.sort(Comparator.comparing(DataComponentKey::name));

        for (DataComponentKey dataComponentKey : dataComponentKeys) {
            Object value = components.get(dataComponentKey);

            if (value == null)
                continue;

            JsonElement parsed = this.parseValue(value);

            if (parsed.isJsonNull())
                continue;

            jsonObject.add(dataComponentKey.name(), parsed);
        }

        return this.gson.toJson(jsonObject);
    }

    public String expandedPrettyPrint(DataComponentContainer components) {
        return this.expandedPrettyPrint(components, false, false);
    }

    public String expandedPrettyPrint(DataComponentContainer components, boolean hideEmpty, boolean collapseArrays) {
        try {
            JsonElement element = JsonParser.parseString(this.prettyPrint(components));
            JsonElement expanded = this.expandElement(element);
            if (hideEmpty) {
                expanded = this.removeEmptyValues(expanded);
            }
            if (collapseArrays) {
                expanded = this.collapseArrays(expanded);
            }
            return this.gson.toJson(expanded);
        } catch (Throwable ignored) {
            return this.prettyPrint(components);
        }
    }

    private JsonElement parseValue(@NotNull Object content) {
        try {
            return switch (content) {
                case NBTTagNumber<?> value -> new JsonPrimitive(value.toString());
                case NBTTagString value -> new JsonPrimitive(value.value());
                case NBTTagCompound value -> this.gson.fromJson(value.toString(), JsonObject.class);
                case NBTTagList<?, ?> value -> {
                    JsonArray jsonArray = new JsonArray();

                    for (Object element : value.tags()) {
                        jsonArray.add(this.parseValue(element));
                    }

                    yield jsonArray;
                }
                default -> new JsonPrimitive(content.toString());
            };
        } catch (Throwable cause) {
            LOGGER.error("Failed to parse NBT data component value", cause);
        }

        return JsonNull.INSTANCE;
    }

    private JsonElement removeEmptyValues(JsonElement element) {
        if (element.isJsonObject()) {
            JsonObject result = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                JsonElement cleaned = this.removeEmptyValues(entry.getValue());
                if (!this.isEmpty(cleaned)) {
                    result.add(entry.getKey(), cleaned);
                }
            }
            return result;
        }
        if (element.isJsonArray()) {
            JsonArray result = new JsonArray();
            for (JsonElement child : element.getAsJsonArray()) {
                result.add(this.removeEmptyValues(child));
            }
            return result;
        }
        return element;
    }

    private boolean isEmpty(JsonElement element) {
        if (element.isJsonObject()) {
            return element.getAsJsonObject().isEmpty();
        }
        if (element.isJsonArray()) {
            return element.getAsJsonArray().isEmpty();
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            return element.getAsString().isEmpty();
        }
        return false;
    }

    private JsonElement collapseArrays(JsonElement element) {
        if (element.isJsonObject()) {
            JsonObject result = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                result.add(entry.getKey(), this.collapseArrays(entry.getValue()));
            }
            return result;
        }
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            if (array.size() >= 10) {
                return new JsonPrimitive("[... " + array.size() + " items]");
            }
            JsonArray result = new JsonArray();
            for (JsonElement child : array) {
                result.add(this.collapseArrays(child));
            }
            return result;
        }
        return element;
    }

    private JsonElement expandElement(JsonElement element) {
        if (element.isJsonObject()) {
            JsonObject result = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                result.add(entry.getKey(), this.expandElement(entry.getValue()));
            }
            return result;
        }

        if (element.isJsonArray()) {
            JsonArray result = new JsonArray();
            for (JsonElement child : element.getAsJsonArray()) {
                result.add(this.expandElement(child));
            }
            return result;
        }

        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String value = element.getAsString();

            try {
                JsonElement parsed = JsonParser.parseString(value);
                if (!parsed.isJsonPrimitive()) {
                    return this.expandElement(parsed);
                }
            } catch (Throwable ignored) {
            }

            String stripped = this.stripSnbtQuotes(value);
            if (!stripped.equals(value)) {
                try {
                    JsonElement parsed = JsonParser.parseString(stripped);
                    if (!parsed.isJsonPrimitive()) {
                        return this.expandElement(parsed);
                    }
                } catch (Throwable ignored) {
                }
            }
        }

        return element;
    }

    private String stripSnbtQuotes(String snbt) {
        if (snbt.length() < 2) {
            return snbt;
        }

        char quote = snbt.charAt(0);
        if ((quote != '"' && quote != '\'') || snbt.charAt(snbt.length() - 1) != quote) {
            return snbt;
        }

        StringBuilder result = new StringBuilder();
        for (int i = 1; i < snbt.length() - 1; i++) {
            char c = snbt.charAt(i);
            if (c == '\\' && i + 1 < snbt.length() - 1) {
                char next = snbt.charAt(i + 1);
                if (next == quote || next == '\\') {
                    result.append(next);
                    i++;
                    continue;
                }
            }
            result.append(c);
        }

        return result.toString();
    }

}