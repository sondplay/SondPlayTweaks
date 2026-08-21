package com.sondplay.tweaks.mixins.late;

import com.sondplay.tweaks.Cfg;
import com.sondplay.tweaks.Log;
import com.sondplay.tweaks.TinyJs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import javax.script.ScriptEngine;
import javax.script.ScriptException;

/**
 * Gives the Lucky Block its expression evaluator back on Java 17.
 *
 * THE DEFECT. mod.lucky.util.ExpressionParser is built around a JDK script engine:
 *
 *     this.scritptEngine = new ScriptEngineManager(null).getEngineByName("JavaScript");
 *
 * That was Nashorn on Java 8. Nashorn was removed in Java 15, so on this pack's Java 17 the field
 * is null and every getInteger / getDouble / getFloat / getBoolean / getString call NPEs on
 * `scritptEngine.eval(...)`. Each of those methods wraps the call in `catch (Exception)`, so the
 * NPE is reported as if the text were malformed:
 *
 *     ExpressionParserException: Invalid input string: 200
 *
 * A literal 200 is rejected exactly as hard as garbage would be. Proven by running the mod's own
 * lookup on this instance's JRE, which returns null.
 *
 * WHAT IT COST HERE. At boot, 100 of the 176 drops in LuckyBlockProperties.txt failed to read their
 * luck and chance, and three of the file's own properties (spawnrate, structureChance,
 * doDropsOnCreativeMode) were rejected — which is the "the Lucky Block often drops nothing"
 * complaint. At runtime it also crashed the server: a drop whose id never got assigned reached
 * `Block.getBlockFromName(null)`, and the falling-block entity ticked with a null block. See
 * MixinLuckyFallingBlockName, which closes that second hole independently.
 *
 * WHY REDIRECT THE eval CALL AND NOT PATCH FIVE METHODS. All five getters funnel into the same
 * `ScriptEngine.eval(String)` instruction, so one redirect covers them with one piece of behaviour
 * to reason about. It also receives the engine as its first argument, which means the null case is
 * handled without our code ever having to reach into the mod's private field.
 *
 * WHY NOT SHIP NASHORN INSTEAD. `new ScriptEngineManager(null)` resolves providers through
 * ServiceLoader.loadInstalled, which searches the platform class loader. A nashorn jar in mods/
 * lands on the application class loader and would never be found — the null would stay null.
 *
 * WHEN THE ENGINE EXISTS, NOTHING CHANGES. On a Java 8 launch the call is forwarded untouched, so
 * this is inert rather than a second implementation competing with the real one.
 */
@Mixin(targets = "mod.lucky.util.ExpressionParser", remap = false)
public abstract class MixinLuckyScriptEngine {

    private static boolean sondplaytweaks$announced = false;

    @Redirect(
        method = {"getString", "getBoolean", "getInteger", "getDouble", "getFloat"},
        at = @At(
            value = "INVOKE",
            // Descritor de METODO nao leva ':' entre nome e argumentos - so o de campo leva.
            // Com o ':' aqui o Mixin nem chega a procurar o alvo: quebra ao fazer o parse, e
            // require=0 nao protege disso porque a falha e anterior a contagem de injecoes.
            // Custou um crash de boot em 16/08/26. O build.sh agora recusa essa forma.
            target = "Ljavax/script/ScriptEngine;eval(Ljava/lang/String;)Ljava/lang/Object;"),
        require = 0,
        remap = false)
    private Object sondplaytweaks$evaluate(ScriptEngine engine, String expression) throws ScriptException {
        if (engine != null) return engine.eval(expression);

        // Switched off: throw rather than NPE. The callers catch Exception either way, so this is
        // the same outcome the unpatched mod produces, just without a stack trace claiming the
        // config is at fault.
        if (!Cfg.luckyExpressions) {
            throw new ScriptException("no JavaScript engine on this JRE (luckyExpressions=false)");
        }

        if (!sondplaytweaks$announced) {
            sondplaytweaks$announced = true;
            Log.info("Lucky Block: this JRE has no JavaScript engine (Nashorn was removed in Java 15);"
                    + " evaluating its expressions directly instead");
        }
        return TinyJs.eval(expression);
    }
}
