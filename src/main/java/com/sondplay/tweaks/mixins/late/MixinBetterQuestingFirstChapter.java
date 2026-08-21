package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Makes the quest book open on the first chapter instead of on nothing.
 *
 * WHAT BETTERQUESTING ALREADY DOES. `GuiQuestLines.initPanel` ends with this:
 *
 *     if (selectedLineId == null && !hasCompletedQuest()) {
 *         selectFirstQuestLine();
 *     }
 *
 * The behaviour is already written and already wanted — a player with nothing selected lands on the
 * first chapter of `QuestLinesOrder.txt`, which in this pack is "T0 Pedra - Base".
 *
 * WHY IT NEVER FIRES HERE. `hasCompletedQuest()` walks the quest database looking for anything this
 * player has finished. Our starting quest completes itself the moment the player enters the world —
 * that was deliberate, so the opening reward is waiting to be claimed rather than needing a quest
 * clicked that is already satisfied. The cost is that by the time the book is first opened the
 * answer is already yes, the auto-select is skipped, and the book opens on no chapter at all.
 *
 * WHAT CHANGES. `selectedLineId` is static, so it survives closing the book but not restarting the
 * game. With this, the first book opened after each launch lands on chapter one; from then on the
 * book remembers whatever chapter was last opened, exactly as before.
 *
 * BetterQuesting guards this for a real reason — a veteran does not want to be thrown back to
 * chapter one every boot. Landing on chapter one is still a good deal better than landing on a
 * blank page, and one click restores the old behaviour for the rest of the session.
 *
 * WHY INJECT HERE AND NOT REDIRECT THE CALL. The method is private and called from exactly one
 * place, so patching the method and patching its single call site are the same change. Injecting
 * into the method avoids having to name the target type in a `@Redirect` handler signature, which
 * a mixin declared with `targets =` cannot do cleanly.
 *
 * WHY NOT JUST DROP THE AUTO-COMPLETE. The starting quest completing on entry is a feature. Undoing
 * it to fix a menu default would trade something wanted for something cosmetic.
 */
@Mixin(targets = "betterquesting.client.gui2.GuiQuestLines", remap = false)
public abstract class MixinBetterQuestingFirstChapter {

    @Inject(method = "hasCompletedQuest", at = @At("HEAD"), cancellable = true, require = 0)
    private void sondplaytweaks$alwaysOfferFirstChapter(CallbackInfoReturnable<Boolean> cir) {
        if (Cfg.bqOpenFirstChapter) cir.setReturnValue(false);
    }
}
