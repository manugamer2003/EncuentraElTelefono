# Encuentra el Teléfono

Juego de fiesta para Android. En cada turno busca un jugador y los demás esconden su móvil por la
casa. Los móviles pitan de vez en cuando y el que busca tiene que encontrarlos por el sonido.
**Gana quien encuentre todos los móviles con más tiempo de sobra.**

## Cómo se juega

1. Todos los móviles en la **misma wifi**.
2. Un móvil pulsa **Ser el anfitrión (la tele)** y crea su monigote: **también juega**. Se pone en
   horizontal y se ve en la tele con «Enviar pantalla» al Chromecast. Ahí salen los monigotes, el
   temporizador y la clasificación.
3. Los demás pulsan **Jugar** en su móvil, escriben su nombre y crean su monigote (color y complemento).
4. En cada turno busca un jugador, elegido **al azar** entre los que aún no han buscado (el anfitrión
   también puede tocarle). Todos los demás esconden su móvil, el de la tele incluido:
   - El que busca cierra los ojos. Su móvil no se esconde.
   - Los demás tienen **3 minutos** para esconder su móvil y pulsar «¡Ya está escondido!» (en el móvil
     de la tele sale un botón grande para eso). Si se acaban los 3 minutos, se sigue igualmente.
   - Cuando todos están listos hay una cuenta atrás de **15 segundos** y después empieza la búsqueda:
     los móviles escondidos bajan el brillo y empiezan a pitar. La tele se sigue viendo igual aunque el móvil anfitrión
     esté escondido.
   - Al encontrar un móvil, se toca su pantalla (en un jugador, después «¡Me ha encontrado!»; en el
     móvil de la tele basta con tocarlo).
   - Si se encuentran todos, el que busca se apunta el tiempo que sobró. Si se acaba el tiempo,
     se apunta 0:00 y los móviles que faltan pitan sin parar hasta que se recuperan.
5. Cuando todos han buscado una vez, la tele enseña quién ha ganado.

Si un móvil escondido se queda sin conexión, en la tele se puede tocar su monigote para marcarlo
como encontrado.

### Dificultad

| Dificultad | Pita cada | Volumen |
|-----------|-----------|---------|
| Fácil     | 3 s       | alto    |
| Normal    | 6 s       | medio   |
| Difícil   | 10 s      | bajo    |

## Abrir el proyecto

Abre esta carpeta con **Android Studio** (File → Open) y pulsa ▶ Run con un móvil conectado por USB
(con la depuración USB activada). Hace falta Android 10 o superior.

## Estructura

```
app/src/main/java/com/encuentraeltelefono/
├── MainActivity.kt        Pantalla principal y navegación
├── AppViewModel.kt        Guarda la partida en curso
├── game/
│   ├── HostGame.kt        Anfitrión: turnos, temporizador, clasificación
│   ├── PlayerGame.kt      Móvil de cada jugador: esconder, pitar, buscar
│   ├── Look.kt            Aspecto del monigote y perfil guardado
│   ├── Beeper.kt          Pitido generado por código
│   └── Difficulty.kt      Dificultades
├── net/
│   ├── Protocol.kt        Mensajes entre móviles
│   ├── Connection.kt      Conexión TCP con mensajes JSON
│   ├── HostServer.kt      Servidor del anfitrión + anuncio en la wifi
│   └── HostFinder.kt      Búsqueda del anfitrión en la wifi
└── ui/
    ├── Monigote.kt        Dibujo y animación de los monigotes
    ├── HostScreen.kt      Pantalla de la tele
    ├── PlayerScreen.kt    Pantalla del móvil de cada jugador
    └── ...
```
