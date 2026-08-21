package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Log;
import io.netty.util.Attribute;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Stops Enchanting Plus from dropping the connection whenever the server answers the client.
 *
 * THE DEFECT is a copy-paste in ChannelHandler.decodeInto. The two sides were written from the same
 * template and only the second half of the client branch was changed:
 *
 *     case CLIENT:
 *         packet.executeClient(((NetHandlerPlayServer) handler).playerEntity);   // wrong cast
 *     case SERVER:
 *         packet.executeServer(((NetHandlerPlayServer) handler).playerEntity);   // right here
 *
 * On the client that handler is a NetHandlerPlayClient, so the cast throws ClassCastException inside
 * the netty decoder. FML treats a throw there as fatal and kills the connection — in single player
 * that is "Connection Lost / A fatal error has occurred during the network handshake", and the world
 * is gone. Reproduced by failing a repair: the server sends an ErrorPacket to show why, and the
 * attempt to show it is what disconnects you.
 *
 * WHY PASSING NULL IS THE WHOLE FIX. The player that cast produces is never read. Of the mod's four
 * packets, three have an empty executeClient; the fourth, ErrorPacket, ignores its argument and
 * reaches the open GUI through Minecraft to write the message into it. So the client branch computes
 * a value nobody uses, and dies doing it.
 *
 * HOW. Two redirects on the client branch only (ordinal 0 — it is emitted before the server branch):
 * the first hands back a null handler, which every checkcast accepts, and the second replaces the
 * field read that would then NPE. executeClient runs with null and does exactly what it did before.
 *
 * Reaching for the real client player instead was the other option and a worse one: it would mean
 * naming net.minecraft.client here, which this mod does not do — see rule 1 in SondPlayTweaks — and
 * it would hand the packet something it never asked for.
 */
@Mixin(targets = "com.aesireanempire.eplus.network.packets.ChannelHandler", remap = false)
public abstract class MixinEnchantingPlusClientPacket {

    private static final String DECODE =
        "decodeInto(Lio/netty/channel/ChannelHandlerContext;Lio/netty/buffer/ByteBuf;"
        + "Lcom/aesireanempire/eplus/network/packets/IPacket;)V";

    private static boolean sondplaytweaks$announced = false;

    /** Client branch: a null handler survives both checkcasts that follow. */
    @Redirect(
        method = DECODE,
        at = @At(
            value = "INVOKE",
            target = "Lio/netty/util/Attribute;get()Ljava/lang/Object;",
            ordinal = 0),
        require = 0,
        remap = false)
    private Object sondplaytweaks$noHandlerOnClient(Attribute<?> attribute) {
        if (!Cfg.eplusClientPacketFix) return attribute.get();
        if (!sondplaytweaks$announced) {
            sondplaytweaks$announced = true;
            Log.info("Enchanting Plus: client packets no longer cast the client handler to the"
                    + " server one, which used to drop the connection on any error message");
        }
        return null;
    }

    /** And the field read that came next, which would now be a null dereference. */
    @Redirect(
        method = DECODE,
        at = @At(
            value = "FIELD",
            target = "Lnet/minecraft/network/NetHandlerPlayServer;field_147369_b:Lnet/minecraft/entity/player/EntityPlayerMP;",
            ordinal = 0),
        require = 0,
        remap = false)
    private EntityPlayerMP sondplaytweaks$noPlayerOnClient(NetHandlerPlayServer handler) {
        return handler == null ? null : handler.field_147369_b;
    }
}
