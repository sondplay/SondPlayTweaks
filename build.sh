#!/bin/bash
# Build do SondPlayTweaks — javac na mao, sem gradle.
#
# Por que sem gradle: o ForgeGradle 1.2 oficial esta morto (403 nos assets desde
# 2022) e o RetroFuturaGradle baixaria MC+MCP inteiro. Nao precisamos: os mixins
# miram classes de MOD (nao ofuscadas) e metodos SRG que ja aparecem literais no
# bytecode, entao nao ha o que remapear e o refmap fica vazio.
#
# -proc:none desliga o annotation processor do Mixin de proposito — ele so serve
# pra gerar esse refmap.
#
# O layout e src/main/java + src/main/resources justamente pra que migrar pro
# RetroFuturaGradle um dia seja so adicionar o build.gradle.
set -e
cd "$(dirname "$0")"

# Manter em sincronia com SondPlayTweaks.VERSION (o script confere abaixo).
MCVER='1.7.10'
VERSION='0.9.81'

# ORDEM DO CLASSPATH IMPORTA.
#
# Em producao o 1.7.10 roda com nomes de CLASSE em MCP (net.minecraft.entity.Entity) mas nomes de
# MEMBRO em SRG (func_145782_y, field_70173_aa). Como nao geramos refmap, o bytecode que emitimos
# precisa ja citar SRG — senao da NoSuchMethodError em runtime.
#
#   deobfed.jar   vanilla com membros SRG      <- TEM QUE VIR PRIMEIRO
#   forgeSrc.jar  vanilla com membros MCP, e as classes do Forge/FML
#
# As duas trazem net.minecraft.*; com o deobfed na frente, o javac resolve vanilla pelo SRG. As
# classes de cpw.mods.fml.* e net.minecraftforge.* so existem no forgeSrc, e nao sao ofuscadas,
# entao vem de la sem problema.
#
# (Era isso que o suspatch antigo contornava com reflexao em tudo: sem um jar SRG no classpath,
#  chamar um metodo do vanilla direto nao tinha como funcionar.)
# ONDE OS JARS DO CLASSPATH MORAM.
#
# Tres raizes, cada uma sobrescrivel pelo ambiente, com um padrao que e onde elas estao nesta
# maquina. Quem clonar o repositorio exporta as suas e compila; quem ja tinha isto funcionando nao
# precisa fazer nada.
#
#   FORGE_CACHE   cache do gradle com o Forge 1.7.10-10.13.4.1614 baixado
#   POLYMC_LIBS   pasta libraries do PolyMC, de onde saem log4j e netty
#   MODS          pasta mods do instance que este mod existe para consertar
#
# Um build.env ao lado deste script e lido antes, se existir - e esta no .gitignore, entao e o
# lugar certo pra guardar caminhos que so valem na sua maquina.
[ -f build.env ] && . ./build.env

# HOME nao serve aqui: no Git Bash ele e POSIX (/c/Users/...) e o javac do Windows precisa de
# C:/... no classpath. Misturar os dois formatos num classpath separado por ';' faz o javac nao
# achar os jars e cuspir cem erros de simbolo, que foi exatamente o que aconteceu. USERPROFILE ja
# vem no formato do Windows; so as barras invertidas e que precisam virar.
WINHOME="${USERPROFILE:-$HOME}"
WINHOME="${WINHOME//\//}"

FORGE_CACHE="${FORGE_CACHE:-$WINHOME/.gradle/caches/minecraft/net/minecraftforge/forge/1.7.10-10.13.4.1614-1.7.10}"
POLYMC_LIBS="${POLYMC_LIBS:-C:/PolyMC/libraries}"
MODS="${MODS:-C:/PolyMC/instances/Saphira III/.minecraft/mods}"

# Jar do vanilla+Forge com membros em SRG.
#
# Ate 17/08/26 isto apontava para um deobfed.jar que morava dentro do instance "Paraiso Fiscal".
# O instance foi apagado e o build parou de existir junto - dependencia de um caminho que nao era
# nosso. Este vem do cache do gradle, que e reproduzivel: mesmos nomes SRG (conferido em
# EntityPlayer.field_71068_ca e NBTTagCompound.func_74762_e), so que num lugar que nao some
# quando alguem limpa um instance do PolyMC.
DEOBF="$FORGE_CACHE/forge-1.7.10-10.13.4.1614-1.7.10-srg.jar"
FORGE="$FORGE_CACHE/forgeSrc-1.7.10-10.13.4.1614-1.7.10.jar"
LOG4J="$POLYMC_LIBS/org/apache/logging/log4j/log4j-api/2.0-beta9-fixed/log4j-api-2.0-beta9-fixed.jar"
# netty: so para o MixinEnchantingPlusClientPacket, cujo handler de @Redirect precisa citar
# io.netty.util.Attribute na assinatura. Mesma versao que o 1.7.10 usa em producao.
NETTY="$POLYMC_LIBS/io/netty/netty-all/4.0.10.Final/netty-all-4.0.10.Final.jar"
MIXIN="$MODS/+unimixins-all-1.7.10-0.3.1.jar"
ORESPAWN="$MODS/Ore-Spawn-Mod-1.7.10.jar"
# O AoA entra no classpath por um motivo so: o MixinAoAHudGarbage precisa citar
# ConfigurationHelper para poder devolver uma instancia de verdade quando a chave
# estiver desligada. Sem isso o interruptor nao teria como voltar atras.
AOA="$MODS/AoA-Tslat-1.1.3-patched20.jar"
# Os dois abaixo existem so para o MixinLanternOnMultipartWall: ele precisa citar o IWall do
# Extra Utilities e o TileMultipart do ForgeMultipart para reconhecer a wall de microbloco.
XU="$MODS/extrautilities-1.2.12.jar"
FMP="$MODS/ForgeMultipart-1.7.12.jar"
# E a CodeChickenLib atras dele: TileMultipart implementa IChunkLoadTile, que mora aqui.
CCL="$MODS/CodeChickenCore-1.4.17.jar"
# E o GTNHLib, pelo MixinAzaleaPottable: e dele o IFlowerPottable, a unica porta de entrada
# sancionada pro vaso de flores. Sem ele no classpath o soft-implement nao compila.
# Por glob, nao pelo numero: atualizar o gtnhlib na pasta de mods nao pode quebrar o build.
GTNHLIB=$(ls "$MODS"/gtnhlib-*.jar 2>/dev/null | sort -V | tail -1)

SRC='src/main/java'
RES='src/main/resources'
OUTJAR="../SondPlayTweaks-$MCVER-$VERSION.jar"

# guarda contra jar publicado anunciando versao diferente da do build
DECLARADA=$(grep -oP 'VERSION\s*=\s*"\K[^"]+' "$SRC/com/sondplay/tweaks/SondPlayTweaks.java")
if [ "$DECLARADA" != "$VERSION" ]; then
    echo "ERRO: build.sh diz $VERSION, SondPlayTweaks.java diz $DECLARADA"
    exit 1
fi

# guarda contra descritor de METODO escrito com ':' antes dos argumentos.
#
# No Mixin, campo e `Lowner;nome:Ltipo;` mas metodo e `Lowner;nome(args)ret` -- sem ':'. Com o
# ':' o Mixin quebra ao fazer o PARSE do alvo, antes de contar injecoes, entao `require = 0` e
# `defaultRequire: 0` nao seguram: o jogo cai no boot com InvalidMemberDescriptorException.
# Aconteceu em 16/08/26 no MixinLuckyScriptEngine. `:(` nunca e valido nas duas formas.
if grep -rn ':(' "$SRC"/com/sondplay/tweaks/mixins/ >/dev/null 2>&1; then
    echo "ERRO: descritor de metodo com ':' antes dos argumentos (use nome(args)ret, sem ':'):"
    grep -rn ':(' "$SRC"/com/sondplay/tweaks/mixins/
    exit 1
fi

# guarda contra @Interface cujo prefixo e o mesmo que uso nos metodos auxiliares.
#
# O Mixin trata TODO metodo que comeca com o prefixo do @Interface como implementacao suave de um
# metodo daquela interface. Como todo auxiliar privado aqui se chama sondplaytweaks$algo, usar esse
# mesmo texto como prefixo faz o Mixin procurar "algo" na interface, nao achar, e descartar o mixin
# inteiro -- em silencio, porque defaultRequire: 0 nao cobre erro de forma. Aconteceu em 20/08/26 no
# MixinAzaleaPottable e a azalea sumiu do vaso.
if grep -rn 'prefix *= *"sondplaytweaks\$"' "$SRC"/com/sondplay/tweaks/mixins/ >/dev/null 2>&1; then
    echo "ERRO: prefixo de @Interface igual ao dos auxiliares (use um proprio da interface):"
    grep -rn 'prefix *= *"sondplaytweaks\$"' "$SRC"/com/sondplay/tweaks/mixins/
    exit 1
fi

for f in "$DEOBF" "$FORGE" "$LOG4J" "$NETTY" "$MIXIN" "$ORESPAWN" "$AOA" "$XU" "$FMP" "$CCL" "$GTNHLIB"; do
    [ -f "$f" ] || { echo "FALTANDO no classpath: $f"; exit 1; }
done

echo "== compilando =="
rm -rf OUT && mkdir -p OUT
find "$SRC" -name '*.java' > .sources
javac -encoding UTF-8 -source 8 -target 8 -nowarn -proc:none \
      -cp "$DEOBF;$FORGE;$LOG4J;$NETTY;$MIXIN;$ORESPAWN;$AOA;$XU;$FMP;$CCL;$GTNHLIB" -d OUT @.sources
rm -f .sources

echo "== conferindo a config =="
# Cfg reescreve o arquivo inteiro no load, entao chave lida e nao gravada e APAGADA na primeira vez
# que o jogo sobe - em silencio, e igual a um ajuste que nunca foi feito. Isto aborta, porque nao ha
# falso positivo possivel: reader sem writer e sempre defeito.
python tools/audit-config-roundtrip.py || exit 1

echo "== conferindo os alvos =="
# Um injector mirando algo que nao existe mais nao falha: defaultRequire e 0 de proposito, entao
# ele simplesmente nao acontece, em silencio, e parece identico a um patch que funciona. Isto le os
# jars instalados e diz quais nao resolvem mais. Informa, nao decide - por isso nunca aborta.
MODS="$MODS" python tools/audit-injection-points.py 2>/dev/null || true

echo "== empacotando =="
cp -r "$RES"/. OUT/
rm -f "$OUTJAR"
jar cfm "$OUTJAR" MANIFEST.MF -C OUT .

echo "== conteudo =="
unzip -l "$OUTJAR" | grep -E '\.class|\.json|MANIFEST'
echo ""
echo "OK -> SondPlayTweaks-$MCVER-$VERSION.jar"
