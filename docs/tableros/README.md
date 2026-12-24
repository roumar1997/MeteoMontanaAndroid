# Fotos de los tableros

`wall.html` dibuja en 3D (luz, sombras y materiales) las paredes de Kilter, Moonboard, Tension y sistema. No son fotos de nadie ni llevan logos.

```bash
node srv.js 1440 640 90 0,1,2,3   # w0.png Kilter, w1 Moonboard, w2 Tension, w3 sistema (necesita Chrome y tarjeta gráfica)
```

Después se pasan a WebP (calidad 86) como `board_*.webp` en `app/src/main/res/drawable-nodpi`. iOS usa las mismas.
