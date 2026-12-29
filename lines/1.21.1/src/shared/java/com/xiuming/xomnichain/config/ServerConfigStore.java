package com.xiuming.xomnichain.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import com.xiuming.xomnichain.XOmniChain;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

public final class ServerConfigStore
{
    private static final Map<UUID, XocConfig> CONFIGS = new HashMap<>();

    private static final Map<UUID, String> ARCHIVE = new HashMap<>();

    private static final int MAX_ARCHIVE_BYTES = 1_000_000;

    private static boolean dirty;

    private static int revision;

    private static final java.util.Map<UUID, Integer> LAST_SEQ = new java.util.HashMap<>();

    private ServerConfigStore()
    {
    }

    public static XocConfig get(ServerPlayer player)
    {
        return CONFIGS.computeIfAbsent(player.getUUID(), uuid -> XocConfig.defaults());
    }

    public static XocConfig find(ServerPlayer player)
    {
        return CONFIGS.get(player.getUUID());
    }

    public static String archive(ServerPlayer player)
    {
        return ARCHIVE.get(player.getUUID());
    }

    public static void putArchive(ServerPlayer player, String optionsJson)
    {
        if (optionsJson == null || optionsJson.isEmpty() || optionsJson.length() > MAX_ARCHIVE_BYTES)
        {
            return;
        }

        if (!ARCHIVE.containsKey(player.getUUID()) || !ARCHIVE.get(player.getUUID()).equals(optionsJson))
        {
            ARCHIVE.put(player.getUUID(), optionsJson);
            dirty = true;
        }
    }

    public static int put(ServerPlayer player, XocConfig config, int seq)
    {
        int accepted = LAST_SEQ.getOrDefault(player.getUUID(), Integer.MIN_VALUE);

        if (seq <= accepted)
        {
            XOmniChain.LOGGER.debug("[chain] dropped out of order config seq={} from {} (accepted={})",
                    seq, player.getScoreboardName(), accepted);

            return -1;
        }

        LAST_SEQ.put(player.getUUID(), seq);

        return put(player, config);
    }

    public static int revision(ServerPlayer player)
    {
        XocConfig config = CONFIGS.get(player.getUUID());

        return config == null ? 0 : config.revision;
    }

    public static int put(ServerPlayer player, XocConfig config)
    {

        boolean clamped = ConfigIO.sanitize(config);
        config.invalidateCaches();
        config.revision = ++revision;
        CONFIGS.put(player.getUUID(), config);
        dirty = true;

        if (clamped)
        {
            XOmniChain.LOGGER.warn("[chain] config from {} was out of range and has been clamped",
                    player.getScoreboardName());
        }

        XOmniChain.LOGGER.info("[chain] config from {}: mode={} blocksPerTick={} miningCooldown={} "
                        + "radius={} forceUpdate={} block(s) {} tag(s)",
                player.getScoreboardName(), config.mode, config.blocksPerTick,
                config.miningCooldownTicks, config.blastChunkRadius,
                config.forceUpdate.blocks().size(), config.forceUpdate.tags().size());

        if (!config.forceUpdate.isEmpty())
        {
            XOmniChain.LOGGER.info("[chain] force update list from {}: blocks={} tags={}",
                    player.getScoreboardName(), config.forceUpdate.blocks(),
                    config.forceUpdate.tags());
        }

        XOmniChain.LOGGER.info("[chain] config v{} applied for {} (groups={})",
                config.revision, player.getScoreboardName(), config.groups.size());

        return config.revision;
    }

    public static void unload(UUID uuid)
    {
        CONFIGS.remove(uuid);
        LAST_SEQ.remove(uuid);
        ARCHIVE.remove(uuid);
    }

    private static Path file(MinecraftServer server)
    {
        return server.getWorldPath(LevelResource.ROOT).resolve("xomnichain").resolve("player_configs.json");
    }

    private static void migrateLegacyFolder(MinecraftServer server)
    {
        try
        {
            Path legacy = server.getWorldPath(LevelResource.ROOT).resolve("xchaindestroy");

            if (Files.exists(legacy) && !Files.exists(file(server).getParent()))
            {
                Files.move(legacy, file(server).getParent());
            }
        }
        catch (Exception ignored)
        {
        }
    }

    public static void load(MinecraftServer server)
    {
        CONFIGS.clear();
        ARCHIVE.clear();
        LAST_SEQ.clear();
        dirty = false;

        migrateLegacyFolder(server);
        loadArchive(server);
        Path path = file(server);

        if (!Files.exists(path))
        {
            return;
        }

        try
        {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            JsonElement root = JsonParser.parseString(json);

            if (!root.isJsonObject())
            {
                return;
            }

            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject().entrySet())
            {
                try
                {
                    CONFIGS.put(UUID.fromString(entry.getKey()), ConfigIO.fromJson(entry.getValue().toString()));
                }
                catch (IllegalArgumentException ignored)
                {
                }
            }
        }
        catch (Exception ignored)
        {
        }
    }

    public static void save(MinecraftServer server)
    {
        if (!dirty)
        {
            return;
        }

        Path path = file(server);

        boolean ok = true;

        try
        {
            JsonObject root = new JsonObject();

            for (Map.Entry<UUID, XocConfig> entry : CONFIGS.entrySet())
            {
                root.add(entry.getKey().toString(),
                        JsonParser.parseString(ConfigIO.toJson(entry.getValue())));
            }

            writeAtomic(path, root.toString());
        }
        catch (IOException e)
        {
            ok = false;
            XOmniChain.LOGGER.error("[chain] could not write player configs to {}", path, e);
        }

        if (!saveArchive(server))
        {
            ok = false;
        }

        if (ok)
        {
            dirty = false;
        }
    }

    private static void writeAtomic(Path path, String content) throws IOException
    {
        Files.createDirectories(path.getParent());
        Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(tmp, content, StandardCharsets.UTF_8);

        try
        {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (AtomicMoveNotSupportedException e)
        {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Path archiveFile(MinecraftServer server)
    {
        return server.getWorldPath(LevelResource.ROOT).resolve("xomnichain").resolve("player_options.json");
    }

    private static void loadArchive(MinecraftServer server)
    {
        Path path = archiveFile(server);

        if (!Files.exists(path))
        {
            return;
        }

        try
        {
            JsonElement root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));

            if (!root.isJsonObject())
            {
                return;
            }

            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject().entrySet())
            {
                try
                {
                    ARCHIVE.put(UUID.fromString(entry.getKey()), entry.getValue().getAsString());
                }
                catch (IllegalArgumentException ignored)
                {

                }
            }
        }
        catch (Exception e)
        {
            XOmniChain.LOGGER.error("[chain] could not read {}", path, e);
        }
    }

    private static boolean saveArchive(MinecraftServer server)
    {
        if (ARCHIVE.isEmpty())
        {
            return true;
        }

        Path path = archiveFile(server);

        try
        {
            JsonObject root = new JsonObject();

            for (Map.Entry<UUID, String> entry : ARCHIVE.entrySet())
            {
                root.addProperty(entry.getKey().toString(), entry.getValue());
            }

            writeAtomic(path, root.toString());
            return true;
        }
        catch (IOException e)
        {
            XOmniChain.LOGGER.error("[chain] could not write {}", path, e);
            return false;
        }
    }
}
