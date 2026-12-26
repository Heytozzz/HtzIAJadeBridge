# HtzIAJadeBridge

Puente para que [Jade](https://modrinth.com/mod/jade) muestre los bloques, muebles, cultivos, mobs y vehículos custom de ItemsAdder.

- `plugin/`: plugin para Paper 26.2.
- `mod/`: mod de cliente Fabric, un jar por versión (26.2, 26.3, 26.4).

## Instalación

**Servidor:** ItemsAdder + `HtzIAJadeBridge-paper-*.jar` en `plugins/`.
Si el cliente es más nuevo que el servidor, se necesita además ViaVersion.

**Cliente:** Fabric Loader, Fabric API, Jade y el jar `HtzIAJadeBridge-fabric-<versión>` que corresponda.

## Compilar (Java 25)

    ./gradlew :plugin:build
    ./gradlew :mod:build -Pmc=26.3

Los jar quedan en `plugin/build/libs/` y `mod/build/libs/`.
GitHub Actions compila todos en cada push (pestaña Actions, sección Artifacts).

## Configuración

`plugins/HtzIAJadeBridge/config.yml` define los nombres de mobs, cultivos y namespaces.
Recarga con `/htzjade reload`.

## Limitaciones

- La herramienta se muestra solo en los bloques con `break_tools_whitelist`; en el resto sirve cualquiera.
- En un barrier se muestra el mueble más cercano (hasta 2,5 bloques).
- Los bloques `TILE` (spawner) comparten estado y no se distinguen.
- El apuntado a mobs usa la hitbox de la entidad base, no la forma del modelo.
