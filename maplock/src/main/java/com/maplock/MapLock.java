package com.maplock;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

public class MapLock implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("maplock");

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(LockStorage::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> LockStorage.unload());

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("maplock")
                .then(Commands.literal("lock").executes(MapLock::lockHeld))
                .then(Commands.literal("unlock")
                    .executes(ctx -> unlock(ctx, heldMapId(ctx)))
                    .then(Commands.argument("id", IntegerArgumentType.integer(0))
                        .executes(ctx -> unlock(ctx, IntegerArgumentType.getInteger(ctx, "id")))))
                .then(Commands.literal("info").executes(MapLock::info))
                .then(Commands.literal("list").executes(MapLock::list))));

        LOGGER.info("MapLock загружен");
    }

    /** id карты в главной руке игрока, или -1. */
    private static int heldMapId(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ItemStack stack = player.getMainHandItem();
        MapId id = stack.get(DataComponents.MAP_ID);
        if (id == null) {
            ctx.getSource().sendFailure(Component.literal("Возьмите заполненную карту в главную руку."));
            return -1;
        }
        return id.id();
    }

    private static int lockHeld(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        int id = heldMapId(ctx);
        if (id < 0) return 0;
        UUID owner = LockStorage.owner(id);
        if (owner != null) {
            ctx.getSource().sendFailure(Component.literal("Карта #" + id + " уже защищена от копирования."));
            return 0;
        }
        LockStorage.lock(id, ctx.getSource().getPlayerOrException().getUUID());
        ctx.getSource().sendSuccess(() -> Component.literal("Карта #" + id + " защищена: копировать её больше нельзя."), false);
        return 1;
    }

    private static int unlock(CommandContext<CommandSourceStack> ctx, int id) throws CommandSyntaxException {
        if (id < 0) return 0;
        CommandSourceStack src = ctx.getSource();
        UUID owner = LockStorage.owner(id);
        if (owner == null) {
            src.sendFailure(Component.literal("Карта #" + id + " не защищена."));
            return 0;
        }
        // Снять защиту может владелец или консоль сервера.
        boolean console = src.getEntity() == null;
        if (!console && !src.getPlayerOrException().getUUID().equals(owner)) {
            src.sendFailure(Component.literal("Снять защиту с карты #" + id + " может только тот, кто её поставил."));
            return 0;
        }
        LockStorage.unlock(id);
        src.sendSuccess(() -> Component.literal("С карты #" + id + " снята защита: её снова можно копировать."), false);
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        int id = heldMapId(ctx);
        if (id < 0) return 0;
        boolean locked = LockStorage.isLocked(id);
        ctx.getSource().sendSuccess(() -> Component.literal(
            "Карта #" + id + (locked ? ": защищена от копирования." : ": не защищена.")), false);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        UUID me = src.getEntity() == null ? null : src.getEntity().getUUID();
        StringBuilder sb = new StringBuilder();
        LockStorage.all().forEach((id, owner) -> {
            if (me == null || me.equals(owner)) sb.append(sb.isEmpty() ? "#" : ", #").append(id);
        });
        String text = sb.isEmpty() ? "Защищённых карт нет." : "Защищённые карты: " + sb;
        src.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
