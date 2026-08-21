package com.sondplay.tweaks.mixins.early;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Stats;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Holds a chunk back from being sent to the client until it has really been populated — but only in
 * the dimensions that need it.
 *
 * THE BUG THIS FIXES. In the OreSpawn dimensions, trees come out visibly cut: birch wood, leaves and
 * emerald blocks missing in chunk-shaped bites. The data on disk is correct — leaving and coming
 * back repairs the tree — and two trees standing next to each other can differ. That combination
 * says the server is right and one packet never arrived.
 *
 * THE MECHANISM, end to end:
 *
 *   1. `EntityPlayerMP.func_70071_h_` is where queued chunks are handed to the player. It sends a
 *      chunk only once `Chunk.func_150802_k()` — isTerrainPopulated — says yes. That is the gate.
 *
 *   2. Hodgepodge's `MixinChunk_SendWithoutPopulation` `@Overwrite`s that method to return
 *      `field_150815_m` instead of `field_76646_k`. Those are different flags:
 *
 *          field_76646_k    set true at the end of populate()          "I am finished"
 *          field_150815_m   set true by func_150804_b, the chunk tick  "I have been ticked once"
 *
 *      A freshly generated chunk near a player is ticked within a tick or two, long before
 *      Hodgepodge's deferred population gets around to it. So the gate opens early and the client
 *      receives raw terrain. That is the whole point of the patch — the player sees ground instead
 *      of void while generation catches up.
 *
 *   3. Population then runs and builds the tree. Ordinary mods write blocks through
 *      `World.func_147465_d`, which calls `markAndNotifyBlock`, which sends a follow-up packet. The
 *      client catches up and nobody notices.
 *
 *   4. OreSpawn does not. `OreSpawnMain.setBlockFast` and `ItemMagicApple.FastSetBlock` write
 *      straight into the chunk's block storage. No notify, no packet — by design, because in
 *      vanilla the chunk has not been sent yet, so the final state goes out in one piece.
 *
 *   With the early send, step 4 happens after the client already has the chunk. Those blocks are
 *   never mentioned again. The tree is whole on the server and cut on the screen, until something
 *   forces a resend.
 *
 * WHY IT IS SCOPED TO A LIST OF DIMENSIONS. Restoring the honest gate everywhere would undo
 * Hodgepodge's feature for the whole game and bring back the wait the player already rejected. The
 * defect needs two ingredients — an early send and a mod that writes blocks without notifying — and
 * only the OreSpawn dimensions have the second one. Everywhere else the early send stays.
 *
 * WHAT THIS DOES NOT TOUCH. Hodgepodge's other three fastload mixins — the deferred population, the
 * generation throttle and the tick-start budget — keep running in every dimension including these.
 * Chunk *generation* is still spread across ticks, so the minute-long freezes do not come back. All
 * that changes is that in these six dimensions the chunk waits for its own population before being
 * handed over, which is what vanilla does.
 *
 * WHY A REDIRECT AND NOT AN OVERWRITE OF OUR OWN. Two mixins cannot sensibly `@Overwrite` the same
 * method; whichever loses is silently discarded. The call site, though, is an ordinary
 * `invokevirtual` inside `func_70071_h_` and nothing has claimed it. Redirecting there leaves
 * Hodgepodge's method intact for its other two callers — `markAndNotifyBlock` and
 * `setBlockMetadataWithNotify` — which are not part of this defect and are better left alone. An
 * earlier attempt patched `markAndNotifyBlock` instead; it produced 4.2 million block updates a
 * minute and fixed nothing, because the writes that lose the tree never go through that method at
 * all.
 *
 * Calling `func_150802_k()` from inside this handler does not recurse: `@Redirect` replaces one
 * instruction in `func_70071_h_`, not the method everywhere.
 *
 * `require = 0` so that a Minecraft or Forge build that moves this call degrades to "the fix does
 * nothing" rather than refusing to boot. `remap = false` because the mod is compiled against
 * SRG-named classes and ships to an SRG runtime.
 */
@Mixin(EntityPlayerMP.class)
public abstract class MixinChunkSendGate {

    @Redirect(
        method = "func_70071_h_()V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/chunk/Chunk;func_150802_k()Z"),
        require = 0,
        remap = false)
    private boolean sondplaytweaks$honestSendGate(Chunk chunk) {
        // Whatever is in force elsewhere — Hodgepodge's stand-in, or vanilla's own field when
        // Hodgepodge is absent or switched off. Untouched dimensions never reach the rest.
        if (!Cfg.honestChunkSendIn(chunk.field_76637_e.field_73011_w.field_76574_g)) {
            return chunk.func_150802_k();
        }

        if (chunk.field_76646_k) {
            Stats.chunkSendPassed.increment();
            return true;
        }

        // Not populated yet. The queue keeps the chunk and retries next tick, which is exactly what
        // vanilla does — this is a delay, never a drop.
        Stats.chunkSendHeld.increment();
        return false;
    }
}
