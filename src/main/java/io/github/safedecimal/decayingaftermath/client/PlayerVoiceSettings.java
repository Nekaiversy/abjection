package io.github.safedecimal.decayingaftermath.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.safedecimal.decayingaftermath.DecayingAftermath;
import io.github.safedecimal.decayingaftermath.network.VoicePreferencePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Client-persistent voice choice; transmitted only as the female preference bit. */
public final class PlayerVoiceSettings {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH =
            FabricLoader.getInstance().getConfigDir().resolve("abjection-voice.json");

    private static boolean female;
    private static boolean registered;

    private PlayerVoiceSettings() {
    }

    /** Load the local preference and send it when joining a server. */
    public static void register() {
        if (registered) return;
        registered = true;
        load();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> sendPreference());
    }

    public static boolean isFemale() {
        return female;
    }

    /** Persist a changed preference before notifying a compatible server. */
    public static void setFemale(boolean value) {
        if (female == value) return;
        female = value;
        save();
        sendPreference();
    }

    private static void sendPreference() {
        if (ClientPlayNetworking.canSend(VoicePreferencePayload.TYPE)) {
            ClientPlayNetworking.send(new VoicePreferencePayload(female));
        }
    }

    private static void load() {
        if (!Files.exists(CONFIG_PATH)) {
            female = false;
            save();
            return;
        }

        try {
            var json = JsonParser.parseString(Files.readString(CONFIG_PATH, StandardCharsets.UTF_8));
            if (!json.isJsonObject()) {
                DecayingAftermath.LOGGER.warn("Cannot load {}: expected a JSON object; keeping the default male voice.", CONFIG_PATH);
                female = false;
                return;
            }
            JsonObject object = json.getAsJsonObject();
            if (!object.has("female") || !object.get("female").isJsonPrimitive()
                    || !object.getAsJsonPrimitive("female").isBoolean()) {
                DecayingAftermath.LOGGER.warn("Cannot load {}: expected a boolean 'female'; keeping the default male voice.", CONFIG_PATH);
                female = false;
                return;
            }
            female = object.get("female").getAsBoolean();
        } catch (Exception exception) {
            // A malformed file is left untouched so no user data is silently discarded.
            female = false;
            DecayingAftermath.LOGGER.warn("Cannot load {}; keeping the default male voice and leaving the file untouched.",
                    CONFIG_PATH, exception);
        }
    }

    private static void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            JsonObject object = new JsonObject();
            object.addProperty("female", female);
            Files.writeString(CONFIG_PATH, GSON.toJson(object) + "\n", StandardCharsets.UTF_8);
        } catch (IOException exception) {
            DecayingAftermath.LOGGER.warn("Cannot save player voice preference to {}.", CONFIG_PATH, exception);
        }
    }
}
