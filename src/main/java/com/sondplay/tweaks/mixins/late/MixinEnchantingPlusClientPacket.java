package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Log;
import cpw.mods.fml.relauncher.Side;
import io.netty.util.Attribute;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Keeps Enchanting Plus from dropping the connection, and lets its error messages arrive.
 *
 * THE DEFECT. decodeInto picks a branch by side and then, in BOTH branches, does the same thing:
 *
 *     INetHandler h = (INetHandler) ctx.channel().attr(NET_HANDLER).get();
 *     packet.executeClient(((NetHandlerPlayServer) h).playerEntity);   // client branch
 *     packet.executeServer(((NetHandlerPlayServer) h).playerEntity);   // server branch
 *
 * On a client the handler is a NetHandlerPlayClient, so the cast throws, netty wraps it, and FML
 * kills the connection over it. On 23/08/26 that was a repair on the enchanting table: the server
 * decided "Not enough bookcases. Required 25", sent the message, and the reply took the connection
 * down instead of showing it.
 *
 * WHY THE LINE NUMBERS MATTER HERE. The first version of this patch only neutralised the FIRST of
 * the two branches, on the reasonable assumption that a client takes the client branch. The crash
 * report says line 42, and the class's own LineNumberTable puts line 42 at bytecode 110 -- inside
 * the SERVER branch. So on this pack a packet arriving at the client took the server branch. The reason
 * is still unknown; FML decides the side purely on the thread name and nothing in the log admits to
 * changing that. What is certain is that assuming the branch was wrong.
 *
 * SO THE PATCH STOPS ASSUMING. Three redirects, none of them tied to a branch:
 *
 *   the side       comes from the thread name, which is FML's own rule, applied again here. If
 *                  something upstream is answering differently, this overrules it; if nothing is,
 *                  this changes nothing.
 *   the handler    is handed on only when it really is a NetHandlerPlayServer, and null otherwise,
 *                  so the cast survives in either branch.
 *   the player     is read only from a handler that exists.
 *
 * WHY NULL IS SAFE FOR THE PLAYER. Nothing on the client side needs it: executeClient ignores its
 * argument in all four of the mod's packets -- ErrorPacket reaches for the Minecraft instance
 * itself and writes the message into the open table GUI. Only executeServer uses the player, and
 * that runs on the server with a real handler, untouched.
 *
 * WHAT THIS FIXES BEYOND THE CRASH. The old patch stopped the disconnect on one branch but left the
 * packet running the wrong half, so the reason a repair failed never reached the screen. It does now.
 */
@Mixin(targets = "com.aesireanempire.eplus.network.packets.ChannelHandler", remap = false)
public abstract class MixinEnchantingPlusClientPacket {

    private static final String DECODE =
        "decodeInto(Lio/netty/channel/ChannelHandlerContext;Lio/netty/buffer/ByteBuf;"
        + "Lcom/aesireanempire/eplus/network/packets/IPacket;)V";

    private static boolean sondplaytweaks$announcedSide = false;
    private static boolean sondplaytweaks$announcedCast = false;

    /** The branch is chosen by the thread, which is the rule FML documents for exactly this. */
    @Redirect(
        method = DECODE,
        at = @At(value = "INVOKE", target = "Lcpw/mods/fml/relauncher/Side;ordinal()I"),
        require = 0,
        remap = false)
    private int sondplaytweaks$sideByThread(Side reported) {
        if (!Cfg.eplusClientPacketFix) return reported.ordinal();
        final Side truth = "Server thread".equals(Thread.currentThread().getName())
                ? Side.SERVER : Side.CLIENT;
        if (truth != reported && !sondplaytweaks$announcedSide) {
            sondplaytweaks$announcedSide = true;
            Log.info("Enchanting Plus: a packet on the " + Thread.currentThread().getName()
                    + " was about to run its " + reported + " half; routing it to " + truth);
        }
        return truth.ordinal();
    }

    /** Only a real server handler is handed on; anything else becomes null, and null survives a cast. */
    @Redirect(
        method = DECODE,
        at = @At(value = "INVOKE", target = "Lio/netty/util/Attribute;get()Ljava/lang/Object;"),
        require = 0,
        remap = false)
    private Object sondplaytweaks$onlyServerHandler(Attribute<?> attribute) {
        final Object handler = attribute.get();
        if (!Cfg.eplusClientPacketFix) return handler;
        if (handler instanceof NetHandlerPlayServer) return handler;
        if (!sondplaytweaks$announcedCast) {
            sondplaytweaks$announcedCast = true;
            Log.info("Enchanting Plus: the net handler here is a "
                    + (handler == null ? "null" : handler.getClass().getSimpleName())
                    + ", not the server one it casts to; passing null so the cast survives");
        }
        return null;
    }

    /** And the field read that follows it. */
    @Redirect(
        method = DECODE,
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/network/NetHandlerPlayServer;"
                   + "field_147369_b:Lnet/minecraft/entity/player/EntityPlayerMP;"),
        require = 0,
        remap = false)
    private EntityPlayerMP sondplaytweaks$noPlayerOnClient(NetHandlerPlayServer handler) {
        return handler == null ? null : handler.field_147369_b;
    }
}
