# CodeLove Node Editor — guía de usuario

[English](README.md) · [Português](pt-BR.md)

> Modo experimental. El editor de Lua sigue siendo el editor principal. Prueba el proyecto en Android antes de usar el editor de nodos en un juego.

## Primeros pasos

Crea un proyecto o selecciona su carpeta. Crea un nuevo archivo Lua mediante la opción Node Editor, preferiblemente `main.lua` en un proyecto nuevo. Entra en el modo visual desde la cabecera, usa **+** para añadir nodos y toca uno para seleccionarlo. La herramienta de parámetros abre un borrador: confirmar aplica y X cancela. Desplaza el área de trabajo y pellizca para cambiar el zoom.

Los puertos triangulares representan **ejecución** (qué acción sigue); los circulares representan **datos** (número, texto o booleano). Conecta un evento con acciones en orden y las salidas de datos con entradas compatibles. Una entrada desconectada usa su valor editable. La vista Lua es de solo lectura. Guardar escribe Lua y metadatos visuales; Play no guarda. En main.lua visual de la raíz, Play puede ejecutar los nodos actuales en una copia de ejecución aislada.

Conserva la carpeta oculta `.codelove/` en tus copias de seguridad. Modificar un Lua creado en Node Editor desde otra aplicación puede invalidar sus nodos asociados; se conserva el Lua real. Los archivos Lua tradicionales siguen siendo editables. Los metadatos de nodos no se incluyen en la exportación normal del juego.

## Ejemplos progresivos

1. **Hola en pantalla:** conecta `love.draw` → Dibujar texto. Valor Hola, X=20, Y=20. Ejecuta. El texto aparece en cada fotograma.
2. **Contador de toques:** en `love.load`, Crear variable `score` como número 0. En `love.touchpressed`, Cambiar variable `score` para aumentar 1. En `love.draw`, Dibujar texto con su valor conectado a Leer variable `score` (número). Guarda y ejecuta: cada toque debe aumentar el número.
3. **Imagen y audio:** coloca `assets/player.png` y `assets/click.ogg` en el proyecto. En `love.load`, Cargar imagen (`player`) → Cargar audio (`click`, Static). En `love.draw`, Dibujar imagen `player` en (100,100). En `love.touchpressed`, Control de audio en Reproducir, nombre `click`. La vista previa no reproduce el juego.
4. **Animación:** para una spritesheet de 128×32 con cuatro fotogramas de 32×32, carga la imagen como `sheet` en `love.load` y después Crear animación `walk`, imagen `sheet`, ancho/alto 32, cantidad 4, FPS 8. Toca la imagen para elegir fotogramas; la secuencia define el orden, p. ej. 2,4,1. Usar primeros fotogramas vuelve al modo de cantidad. En `love.update`, Actualizar animación `walk`; en `love.draw`, Dibujar animación `walk` en (100,100). Las imágenes deben existir en el proyecto.
5. **Física:** en `love.load`, crea mundo (X=0,Y=500), cuerpo dinámico `box` centrado en (100,50), tamaño 32×32, y cuerpo estático `floor` centrado en (160,220), tamaño 320×20. En `love.update`, Actualizar física. En `love.draw`, dibuja rectángulo 32×32 y conecta X/Y a operaciones que restan 16 a las salidas de posición X/Y. Dibuja el suelo en (0,210), ancho 320, alto 20. Adapta a la pantalla. Los cuerpos de colisión no se dibujan automáticamente; este ejemplo dibuja una representación sin rotación. Para girar imágenes o animaciones, conecta la salida del ángulo físico.

## Referencia de nodos

**Títulos de nodos:** la operación elegida aparece en la caja, por ejemplo Sumar (+), Restar (-), Mayor que (>) e Igual a (==). El catálogo conserva las familias de operaciones.

### Eventos

- **`love.load`** — Se ejecuta una vez al iniciar; inicializa recursos y estado.
- **`love.update`** — Se ejecuta en cada actualización; la salida numérica `dt` representa el tiempo transcurrido en segundos. Conéctala a cálculos ejecutados en este evento, como velocidad × dt.
- **`love.draw`** — Se ejecuta en cada fotograma renderizado; dibuja contenido visible.
- **`love.keypressed`** — Se pulsó una tecla.
- **`love.keyreleased`** — Se soltó una tecla.
- **`love.mousepressed`** — Se pulsó un botón del ratón.
- **`love.mousereleased`** — Se soltó un botón del ratón.
- **`love.touchpressed`** — Comenzó un toque.
- **`love.touchmoved`** — Se movió un toque activo.
- **`love.touchreleased`** — Terminó un toque.
- **`love.focus`** — Cambió el foco de la ventana.
- **`love.resize`** — Cambió el tamaño de la ventana del juego.

### Valores

- **Texto** — Entrega texto literal, p. ej. Hola.
- **Número** — Entrega un número, p. ej. 32 o 0,5.
- **Booleano** — Entrega verdadero o falso.

### Variables

- **Crear variable** — Crea o sustituye una variable con nombre de tipo número, texto, booleano o tabla; conecta a la ejecución.
- **Leer variable** — Entrega el valor actual del mismo nombre y tipo.
- **Cambiar variable** — Aumenta/disminuye un número o invierte un booleano.

Al duplicar una tabla, la copia recibe su propio nombre (como player_2) y campos independientes. Una tabla no puede convertirse en un tipo escalar ni eliminarse mientras existan referencias a sus campos. La referencia a una propiedad conocida debe usar el tipo declarado.

### Matemáticas

- **Operación matemática** — Dos entradas numéricas A y B. Selecciona +, −, ×, ÷, resto (%) o potencia (^); entrega un número. Ej.: 10 + 5 = 15.

**Raíz cuadrada** — Los números literales deben ser no negativos. Una entrada calculada negativa devuelve cero.

La división y el resto requieren un divisor distinto de cero. La potencia debe producir un resultado real y finito. Los cálculos fijos inválidos no pueden aplicarse; los cálculos dinámicos inválidos producen un error explícito durante la ejecución.

### Comparación

- **Comparación** — Compara A y B por igual, distinto, mayor, menor, mayor/igual o menor/igual. La igualdad admite texto, número y booleano; la ordenación exige números. Ej.: 8 > 3 → verdadero.

### Lógica

- **Y (AND)** — Verdadero solo si ambas entradas son verdaderas.
- **O (OR)** — Verdadero si al menos una entrada es verdadera.
- **NO (NOT)** — Invierte un booleano.

### Control de flujo

- **Si (IF)** — Ejecuta la rama verdadera si la condición es verdadera y después la continuación.
- **Si / Si no** — Ejecuta una de las ramas verdadera/falsa y después la continuación.
- **Repetir (FOR)** — Repite su cuerpo una cantidad numérica de veces y después continúa. No entrega índice; evita cantidades excesivas.

### Integración Lua

- **Leer número externo** — Lee un número global o de módulo, p. ej. player.health.
- **Definir número externo** — Asigna un número a una referencia externa existente.
- **Leer texto externo** — Lee texto de una referencia externa.
- **Definir texto externo** — Asigna texto a una referencia externa.
- **Leer booleano externo** — Lee un booleano externo.
- **Definir booleano externo** — Asigna un booleano a una referencia externa.
- **Cargar módulo** — Carga un módulo con require; usa nombre con puntos sin .lua.
- **Llamar función** — Llama una función externa sin argumentos.
- **Llamar función (1 arg.)** — Llama una función externa con un argumento de datos; sin salida de retorno.

### Gráficos

- **Definir color** — Define RGBA de dibujo, cada canal 0–1; afecta dibujos posteriores.
- **Color de fondo** — Define el color de fondo del juego (RGBA).
- **Dibujar rectángulo** — Dibuja rectángulo relleno desde X/Y de la esquina superior izquierda, ancho y alto.
- **Dibujar círculo** — Dibuja círculo relleno por centro X/Y y radio.
- **Dibujar línea** — Dibuja línea desde X1/Y1 hasta X2/Y2.
- **Dibujar texto** — Dibuja un valor como texto en X/Y.
- **Ancho de pantalla** — Entrega el ancho actual de la pantalla.
- **Alto de pantalla** — Entrega el alto actual de la pantalla.

### Imágenes

- **Cargar imagen** — Carga una imagen por nombre y ruta relativa al proyecto; normalmente en love.load. La ventana muestra imágenes decodificables por Android.
- **Dibujar imagen** — Dibuja la imagen cargada en X/Y, ángulo en grados y escala uniforme (1 = tamaño original).

### Audio

- **Cargar audio** — Carga sonido por nombre. Static para efectos breves, Stream para música; la escucha Android puede admitir formatos distintos de LÖVE.
- **Control de audio** — Elige reproducir/reanudar, pausar o detener un recurso cargado.
- **Repetir audio** — Define si la reproducción se repite.
- **Volumen del audio** — Define volumen de 0 (silencio) a 1 (máximo).

### Tablas (listas)

- **Crear lista** — Crea una lista vacía con nombre.
- **Añadir elemento** — Añade número, texto o booleano al final.
- **Reemplazar elemento** — Reemplaza elemento existente por índice desde 1 y tipo.
- **Leer elemento** — Entrega elemento existente por índice desde 1 y tipo esperado.
- **Eliminar elemento** — Elimina elemento por índice; los posteriores cambian de posición.
- **Cantidad de elementos** — Entrega la cantidad de elementos.

Las posiciones introducidas directamente o mediante un nodo Número deben ser enteros positivos. Las posiciones calculadas se redondean hacia abajo (1,9 selecciona el elemento 1); las posiciones fuera de la lista siguen produciendo un error.

### Física

- **Crear mundo físico** — Crea el único mundo físico con gravedad X/Y. Y positivo apunta hacia abajo.
- **Actualizar física** — Avanza el mundo; conecta una vez a love.update.
- **Crear cuerpo rectangular** — Crea rectángulo con nombre, centro X/Y, ancho y alto, dinámico o estático. No lo dibuja automáticamente.
- **Definir velocidad** — Define la velocidad horizontal y vertical del cuerpo nombrado.
- **Aplicar impulso** — Aplica impulso puntual en X/Y a un cuerpo dinámico.
- **Posición X del cuerpo** — Entrega X del centro del cuerpo.
- **Posición Y del cuerpo** — Entrega Y del centro del cuerpo.
- **Ángulo del cuerpo (grados)** — Entrega la rotación del cuerpo en grados.
- **Comprobar contacto** — Entrega si dos cuerpos nombrados están en contacto ahora. No es evento de colisión.

### Animaciones

- **Crear animación** — Crea animación de imagen nombrada, ancho/alto de fotograma, cantidad o secuencia seleccionada y FPS. La cuadrícula empieza arriba a la izquierda.
- **Actualizar animación** — Avanza la animación nombrada; conecta una vez a love.update.
- **Dibujar animación** — Dibuja fotograma actual en X/Y, ángulo en grados y escala.

### Depuración

- **Imprimir en consola** (`print`) — Envía un valor a la consola de ejecución, no a la pantalla. Úsalo para depurar.

## Limitaciones importantes

- Solo `love.update` expone su argumento (`dt`) como salida de datos. Los demás argumentos aparecen en Lua generado, pero todavía no tienen salidas visuales. Usar `dt` en otro evento bloquea la vista previa, el guardado y la ejecución; guarda el resultado en una variable para usarlo en otro evento. No hay filtros específicos de entrada, salida de índice de repetición ni conversión de Lua arbitrario a nodos.
- Variables y listas nombradas existen en Lua generado durante una sesión, no como almacenamiento permanente. Nombre y tipo deben coincidir. Variables locales no definidas entregan 0, texto vacío o falso. Las listas empiezan en 1.
- Integración Lua exige referencias existentes. Usa globales con puntos como `player.health` o campos de módulo como `modules.player:stats.health`. Funciones con cero o un argumento, sin salida de retorno ni self implícito.
- Física admite un mundo y cuerpos rectangulares; las vistas ilustran parámetros literales, no ejecutan Box2D. La comprobación de contacto puede perder colisiones breves. Las animaciones usan fotogramas de tamaño igual en cuadrícula, se repiten en bucle y no tienen atlas irregular, línea de tiempo ni eventos de fotograma. La secuencia personalizada tiene un límite de 1024 caracteres e índices positivos únicos. Imágenes grandes pueden reducirse en la vista previa; los archivos del juego no cambian.
- El soporte de vista previa Android de imagen/audio no es idéntico a LÖVE. Recursos ausentes, incompatibles, ambiguos o dependientes de ejecución pueden no tener vista previa. Prueba el juego real y la exportación.
