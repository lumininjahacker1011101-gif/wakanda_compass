# Wakanda Compass (Forge 1.20.1 / 47.4.28)

Mod de logica (somente servidor) que faz o item **`kubejs:wakanda_compass`** (criado no KubeJS)
localizar o bloco **`palladium:heart_shaped_herb`**. Nao registra itens nem blocos, nao altera
receita, textura ou ID.

## Status honesto
- O codigo-fonte esta completo, mas **NAO foi compilado nem testado em jogo** por quem o escreveu
  (o ambiente de geracao nao tinha acesso aos servidores do Forge/Gradle/Mojang). Apenas uma
  verificacao de sintaxe Java foi feita. Pode haver erros de compilacao a corrigir.

## Como compilar (Java 17)
Opcao A - local:
```
./gradlew build          (Windows: gradlew.bat build)
```
O jar sai em `build/libs/wakandacompass-1.0.0.jar` (ja reofuscado pelo ForgeGradle).

Opcao B - sem instalar nada: suba esta pasta para um repositorio no GitHub; a Action
`.github/workflows/build.yml` compila e publica o jar como artefato do workflow.

## Instalacao
- **Servidor**: coloque o jar em `mods/` (obrigatorio).
- **Clientes**: opcional (toda a logica e do servidor; `displayTest=IGNORE_ALL_VERSION`).
  Instalar nos 3 clientes tambem e inofensivo.
- Palladium + addon Pantera Negra e KubeJS sao dependencias *opcionais*: sem o bloco o mod
  apenas avisa no log e na action bar.

## Uso
Segure a bussola e clique com o botao direito. A action bar mostra direcao (com seta relativa a
onde voce olha), distancia e coordenadas, atualizando a cada 0,5 s enquanto a bussola estiver
na mao. Clique de novo para recalcular a flor mais proxima.

Comandos (op nivel 2): `/wakandacompass info` e `/wakandacompass rescan`.

## Como funciona
- `ChunkEvent.Load` apenas enfileira o chunk; a varredura roda no tick do servidor (ate 8 chunks e
  1,5 ms por tick por dimensao) usando `getChunkNow` (nunca carrega/gera chunks) e a paleta da
  secao (`maybeHas`) para pular secoes sem o bloco.
- Chunks perto dos jogadores sao reenfileirados a cada 10 s (pega flores colocadas por comandos/outros mods).
- Registro persistente por dimensao via `SavedData` (`data/wakandacompass_herbs.dat`), sem duplicatas;
  atualizado ao colocar, quebrar ou explodir a flor; flores sumidas sao removidas ao serem detectadas.

## Limitacoes conhecidas
- So encontra flores em chunks que ja foram carregados desde a instalacao do mod. Areas ja
  geradas antes disso so entram no registro quando alguem passar por la (o mod nao le arquivos de regiao).
- Cada dimensao tem seu registro; a bussola so aponta para flores da dimensao atual.
- Flores removidas por agua, pistons ou outros mods com o chunk descarregado so saem do registro
  quando o chunk for carregado de novo ou a bussola apontar para elas.
- O jogador precisa estar com a bussola em uma das maos para a atualizacao continua.
- A action bar mostra uma linha por vez: nos primeiros 1,5 s aparece "Flor de Wakanda encontrada!",
  depois a linha com direcao, distancia e X/Y/Z.

## Teste sugerido
1. `/give @s kubejs:wakanda_compass`, clique direito sem nenhuma flor catalogada: deve aparecer a mensagem "Nenhuma Heart-Shaped Herb catalogada...".
2. `/setblock ~ ~ ~5 palladium:heart_shaped_herb`, depois `/wakandacompass info` (deve mostrar 1 apos alguns segundos ou apos `rescan`) e clique direito.
3. Afaste-se, gire e confira a seta; quebre a flor e clique de novo.
4. Reinicie o servidor e repita `info` para conferir a persistencia.
5. Repita no Nether/End e com 2+ jogadores.
