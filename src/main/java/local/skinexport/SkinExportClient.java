package local.skinexport;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Stream;

public final class SkinExportClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("skin-steal");
    private ClientPacketListener activeExport;

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registries) ->
            dispatcher.register(ClientCommands.literal("steal")
                .then(ClientCommands.argument("player", StringArgumentType.string())
                    .suggests((ctx, builder) -> {
                        Minecraft client = ctx.getSource().getClient();
                        ClientPacketListener connection = client.getConnection();
                        if (connection == null || client.level == null) return builder.buildFuture();
                        return SharedSuggestionProvider.suggest(Stream.concat(
                            connection.getOnlinePlayers().stream().map(info -> info.getProfile().name()),
                            client.level.players().stream().map(player -> player.getGameProfile().name())
                        ).distinct().map(StringArgumentType::escapeIfRequired), builder);
                    })
                    .executes(ctx -> export(ctx.getSource(), StringArgumentType.getString(ctx, "player"))))));
    }

    private int export(FabricClientCommandSource source, String name) {
        Minecraft client = source.getClient();
        ClientPacketListener connection = client.getConnection();
        if (connection == null || client.level == null) return error(source, "Сначала зайди в мир.");
        if (activeExport == connection) return error(source, "Дождись завершения предыдущего сохранения.");

        AbstractClientPlayer player = client.level.players().stream()
            .filter(entry -> entry.getGameProfile().name().equalsIgnoreCase(name))
            .findFirst().orElse(null);
        PlayerInfo info = player == null ? connection.getPlayerInfoIgnoreCase(name)
            : connection.getPlayerInfo(player.getGameProfile().id());
        if (player == null && info == null) {
            return error(source, "Клиент не получил данные об игроке «" + name + "».");
        }

        var profile = info == null ? player.getGameProfile() : info.getProfile();
        Supplier<PlayerSkin> currentSkin = player == null ? info::getSkin : player::getSkin;
        Identifier defaultTexture = DefaultPlayerSkin.get(profile).body().texturePath();
        PlayerSkin selected = currentSkin.get();
        activeExport = connection;

        if (selected.body().texturePath().equals(defaultTexture) && profile.properties().containsKey("textures")) {
            source.sendFeedback(Component.literal("Ожидание текстуры игрока «" + profile.name() + "»…"));
            client.getSkinManager().get(profile).copy().orTimeout(20, TimeUnit.SECONDS)
                .whenCompleteAsync((loaded, failure) -> {
                    if (client.getConnection() != connection) {
                        finish(connection);
                        return;
                    }
                    if (connection.getPlayerInfo(profile.id()) != info) {
                        finish(connection);
                        error(source, "Данные об игроке изменились. Повтори команду.");
                        return;
                    }
                    PlayerSkin refreshed = currentSkin.get();
                    if (failure != null || refreshed.body().texturePath().equals(defaultTexture)) {
                        finish(connection);
                        error(source, "Клиент не смог подтвердить текущую текстуру скина.");
                    } else {
                        save(source, connection, profile.name(), refreshed);
                    }
                }, client);
        } else {
            save(source, connection, profile.name(), selected);
        }
        return Command.SINGLE_SUCCESS;
    }

    private void save(FabricClientCommandSource source, ClientPacketListener connection, String name, PlayerSkin skin) {
        Minecraft client = source.getClient();
        Identifier id = skin.body().texturePath();
        var folder = client.gameDirectory.toPath().resolve("saved-skins");
        CompletableFuture<java.nio.file.Path> export;
        try {
            if (client.getTextureManager().getTexture(id) instanceof DynamicTexture texture) {
                var image = texture.getPixels();
                if (image == null) throw new IOException("Texture has no readable pixels: " + id);
                int width = image.getWidth();
                int height = image.getHeight();
                int[] argb = image.getPixels();
                export = CompletableFuture.supplyAsync(() -> SkinFiles.savePixels(folder, name, width, height, argb));
            } else {
                var resource = client.getResourceManager().getResource(id)
                    .orElseThrow(() -> new IOException("Texture is unavailable: " + id));
                export = CompletableFuture.supplyAsync(() -> SkinFiles.saveResource(folder, name, resource::open));
            }
        } catch (IOException | RuntimeException failure) {
            finish(connection);
            LOGGER.warn("Could not read player texture {}", id, failure);
            error(source, "Не удалось прочитать текстуру скина.");
            return;
        }

        export.whenCompleteAsync((path, failure) -> {
            finish(connection);
            if (failure != null) LOGGER.warn("Could not save skin for {}", name, failure);
            if (client.getConnection() != connection) return;
            if (failure != null) {
                error(source, "Не удалось записать PNG в папку saved-skins.");
            } else {
                source.sendFeedback(Component.literal("Скин игрока «" + name + "» сохранён: saved-skins/" + path.getFileName()));
            }
        }, client);
    }

    private void finish(ClientPacketListener connection) {
        if (activeExport == connection) activeExport = null;
    }

    private static int error(FabricClientCommandSource source, String message) {
        source.sendError(Component.literal(message));
        return 0;
    }
}
