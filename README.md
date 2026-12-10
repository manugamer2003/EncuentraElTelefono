# Encuentra el Teléfono

Juego de fiesta para Android. En cada turno busca un jugador y los demás esconden su móvil por la
casa. Los móviles pitan de vez en cuando y el que busca tiene que encontrarlos por el sonido.
**Gana quien encuentre todos los móviles con más tiempo de sobra.**

## Cómo se juega

1. Todos los móviles en la **misma wifi**, o con una **sala por internet** (ver más abajo).
2. Un móvil pulsa **Ser el anfitrión (la tele)** y crea su monigote: **también juega**. Se pone en
   horizontal y se ve en la tele con «Enviar pantalla» al Chromecast. Ahí salen los monigotes, el
   temporizador y la clasificación.
3. Los demás pulsan **Jugar** en su móvil, escriben su nombre y crean su monigote (color, cabeza, cara y ropa, cada cosa con su color, o uno al azar).
4. En cada turno busca un jugador, elegido **al azar** entre los que aún no han buscado (el anfitrión
   también puede tocarle). Todos los demás esconden su móvil, el de la tele incluido:
   - El que busca cierra los ojos. Su móvil no se esconde.
   - Los demás tienen **3 minutos** (en la partida clásica) para esconder su móvil y pulsar «¡Ya está escondido!»
     (en el móvil de la tele sale un botón grande para eso). Si se acaba el tiempo, se sigue igualmente.
   - Cuando todos están listos hay una cuenta atrás (**15 segundos** en la clásica) y después empieza la búsqueda:
     los móviles escondidos bajan el brillo y empiezan a pitar. La tele se sigue viendo igual aunque el móvil anfitrión
     esté escondido.
   - Al encontrar un móvil, se toca su pantalla (en un jugador, después «¡Me ha encontrado!»; en el
     móvil de la tele basta con tocarlo).
   - Si se encuentran todos, el que busca se apunta el tiempo que sobró. Si se acaba el tiempo,
     se apunta 0:00 y los móviles que faltan pitan sin parar hasta que se recuperan.
5. Cuando todos han buscado (una vez, o las rondas que se hayan elegido), la tele enseña quién ha ganado.
   Con varias rondas se suma el tiempo de sobra de todas.

Si un móvil escondido se queda sin conexión, en la tele se puede tocar su monigote para marcarlo
como encontrado.

### Modo espectador

Un móvil que no juega puede pulsar **👀 Solo mirar (espectador)** en el inicio y entrar en la partida
(por la misma wifi o con el código de la sala). Enseña lo mismo que la tele: los monigotes, los
tiempos y la clasificación, pero sin botones. Sirve para emitirlo al Chromecast con «Ver en la tele»
desde un móvil que no se esconde, así el móvil anfitrión puede jugar y esconderse tranquilo.
Si se corta la conexión, el espectador vuelve a entrar solo en la sala.

### Tipo de partida

En la sala, el anfitrión elige el tipo de partida (se recuerda para la próxima vez):

| Partida   | Esconder | Cuenta atrás | Buscar | Pitan cada | Volumen | Rondas |
|-----------|----------|--------------|--------|------------|---------|--------|
| Rápida    | 1 min    | 10 s         | 2 min  | 3 s        | alto    | 1      |
| Clásica   | 3 min    | 15 s         | 3 min  | 6 s        | medio   | 1      |
| Larga     | 5 min    | 15 s         | 5 min  | 10 s       | bajo    | 2      |

Con **Personalizada** se escribe cada tiempo a mano y se marca si son minutos o segundos: el tiempo
para esconder (10 s a 30 min), la cuenta atrás (3 s a 2 min), el tiempo para buscar (10 s a 60 min) y
cada cuánto pitan (1 s a 1 min). También se elige el volumen y las rondas (de 1 a 5 veces que busca cada uno).

## Salas por internet

En vez de usar la misma wifi, el anfitrión puede pulsar **Crear sala por internet**. En la tele sale
un código de 6 letras y los demás lo escriben al pulsar **Jugar**. Así:

- No hace falta estar en la misma wifi: vale con datos móviles.
- Nadie ve la IP de nadie: todos los móviles hablan solo con los servidores de Firebase (Google).
- Cada móvil entra con una cuenta anónima, sin correo ni contraseña.
- El móvil de la tele sí tiene que estar en la wifi del Chromecast para poder emitir.

Para que aparezca esta opción, la app se compila con la configuración de un proyecto de Firebase.
Solo hace falta hacerlo una vez:

1. En la [consola de Firebase](https://console.firebase.google.com/) crea un proyecto y añade una
   app Android con el paquete `com.encuentraeltelefono`.
2. Descarga `google-services.json` y ponlo en la carpeta `app/` (no se sube a GitHub).
3. **Authentication** → Método de acceso → activa **Anónimo**.
4. **Firestore Database** → Crear base de datos (en producción; la ubicación más cercana, por
   ejemplo `europe-southwest1`, Madrid).
5. **Firestore Database** → **Reglas**: pega el contenido de [`firestore.rules`](firestore.rules) y pulsa
   **Publicar**.
6. (Opcional) Para que las salas olvidadas se borren solas: Firestore Database → **TTL** → crea una
   política con el campo `caduca` para los grupos de colecciones `salas`, `jugadores` y `buzon`.

Sin `google-services.json` la app funciona igual, pero solo por wifi.

El plan gratuito de Firebase sobra: por internet el reloj no se manda cada segundo (cada móvil
cuenta los segundos por su cuenta) y una partida hace pocas escrituras.

## Abrir el proyecto

Abre esta carpeta con **Android Studio** (File → Open) y pulsa ▶ Run con un móvil conectado por USB
(con la depuración USB activada). Hace falta Android 8 o superior.

## Estructura

```
app/src/main/java/com/encuentraeltelefono/
├── MainActivity.kt        Pantalla principal y navegación
├── AppViewModel.kt        Guarda la partida en curso
├── game/
│   ├── HostGame.kt        Anfitrión: turnos, temporizador, clasificación
│   ├── PlayerGame.kt      Móvil de cada jugador: esconder, pitar, buscar
│   ├── Look.kt            Aspecto del monigote y perfil guardado
│   ├── GameSettings.kt    Tipos de partida y ajustes personalizados
│   ├── TvView.kt          Lo que se ve en la tele (anfitrión y espectador)
│   ├── Beeper.kt          Pitido generado por código
│   └── Difficulty.kt      Pitido de versiones anteriores y formato de tiempos
├── net/
│   ├── Protocol.kt        Mensajes entre móviles
│   ├── Connection.kt      Conexión TCP con mensajes JSON
│   ├── Link.kt            Lo común a la wifi y a las salas por internet
│   ├── HostServer.kt      Servidor del anfitrión + anuncio en la wifi
│   ├── HostFinder.kt      Búsqueda del anfitrión en la wifi
│   ├── Rooms.kt           Salas por internet: Firebase y códigos de sala
│   ├── RoomHost.kt        El anfitrión de una sala por internet
│   └── RoomClient.kt      Un jugador dentro de una sala por internet
└── ui/
    ├── Monigote.kt        Dibujo y animación de los monigotes
    ├── HostScreen.kt      Pantalla de la tele
    ├── PlayerScreen.kt    Pantalla del móvil de cada jugador
    ├── GameSettingsPicker.kt  Elegir el tipo de partida
    └── ...
```
