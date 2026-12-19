# NPC Farmer (Forge 1.20.1, solo servidor)

Mod **server-side** para Forge 1.20.1. Los jugadores pueden conectarse **sin tener el mod instalado** (vanilla o Forge).

## Funciones

### NPCs AFK
Jugadores falsos que el servidor trata como jugadores reales, así que mantienen la zona activa aunque no haya nadie conectado:
- cargan los chunks a su alrededor (distancia de simulación del servidor),
- **crecen los cultivos** (random ticks) y **aparecen mobs**: `/forceload` no consigue ninguna de las dos cosas,
- se guardan y vuelven solos al reiniciar el servidor.

| Comando | Quién | Descripción |
|---|---|---|
| `/npc spawn <nombre> [skin]` | jugadores* / OP | Crea un NPC en tu posición. `skin`: `gojo`, `toji` o el nombre de un jugador premium. Sin `skin` usa la tuya. |
| `/npc remove <nombre>` | dueño / OP | Elimina el NPC. |
| `/npc tphere <nombre>` | dueño / OP | Trae el NPC a tu posición. |
| `/npc list` | todos | Lista los NPCs, su dueño y su posición. |

\* Si `playersCanSpawn = true`, hasta `maxNpcsPerPlayer` NPCs por jugador. Desde la consola: `execute in minecraft:overworld positioned X Y Z run npc spawn Nombre`.

Comportamiento de los NPCs (configurable):
- invulnerables (salvo `/kill` y el vacío; si mueren se eliminan),
- los mobs no los toman como objetivo (evita creepers en las granjas),
- no recogen ítems ni experiencia,
- no provocan phantoms,
- en el tab aparecen como `[AFK] Nombre`.

### Recoger aldeanos
**Shift + clic derecho con la mano vacía** sobre un aldeano lo guarda en un **huevo de aldeano** con todos sus datos (oficio, nivel, comercios, nombre). Al usar el huevo (o desde un dispensador) vuelve exactamente igual. Al recogerlo se liberan su cama y su bloque de trabajo.

Protecciones: el huevo no se puede usar en spawners ni sobre otros mobs, y el aldeano se elimina antes de entregar el huevo, así que no se puede duplicar.

## Configuración
`config/npcfarmer-common.toml` (se crea al primer arranque):

```toml
[npc]
playersCanSpawn = true
maxNpcsPerPlayer = 1
invulnerable = true
mobsIgnoreNpcs = true
pickupItems = false
tabPrefix = true

[villagers]
captureEnabled = true
requireEmptyHand = true
```

## Limitaciones
- Los NPCs ocupan plaza en el límite de jugadores (`max-players`).
- Cuentan como jugadores despiertos: para poder saltar la noche usa `/gamerule playersSleepingPercentage` (por ejemplo, `50`).

## Compilar
Requiere JDK 17 o superior (Gradle descarga el JDK 17 para Minecraft si hace falta).

```bash
./gradlew build
```

El jar para el servidor es `build/libs/npcfarmer-<versión>.jar` (**no** el `-unobfuscated`). Va en la carpeta `mods/` del servidor; los clientes no lo necesitan.

Para probarlo en local: `./gradlew runServer`.
