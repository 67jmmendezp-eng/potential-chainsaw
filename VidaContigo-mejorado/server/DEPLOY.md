# Despliegue seguro del Backend de VidaContigo (Gemini + Mapas/Places)

## 1. Seguridad de credenciales
- La clave de **Google Gemini API** (`GEMINI_API_KEY`) se configura **únicamente como variable de entorno en el servidor**, nunca dentro del APK ni en archivos subidos a Git.
- Opcionalmente puedes añadir `GOOGLE_MAPS_API_KEY` si quieres usar **Google Places API (New)**; si no la configuras, el servidor utiliza **OpenStreetMap (Overpass / Nominatim)** con caché de 2 minutos sin coste de API.

## 2. Probar en tu PC (desarrollo local / emulador)
```bash
cd server
set GEMINI_API_KEY=TU_CLAVE_GEMINI
node server.js
```
Comprueba que responde: `http://localhost:8787/health`

## 3. Desplegar en la nube (Render / Railway / Cloud Run)
### Opción A: Render (con `render.yaml`)
1. Sube la carpeta del proyecto (sin `.env`) a GitHub.
2. En Render -> **New Blueprint** -> selecciona el repo (usa `server/render.yaml`).
3. En Render -> **Environment** añade el secreto `GEMINI_API_KEY` (y opcionalmente `GOOGLE_MAPS_API_KEY`).
4. Copia la URL HTTPS generada (ej. `https://vidacontigo-backend.onrender.com`).

### Opción B: Google Cloud Run (Docker)
```bash
cd server
gcloud run deploy vidacontigo-backend --source . --region europe-west1 --allow-unauthenticated --set-env-vars GEMINI_MODEL=gemini-4-hydrogen --set-secrets GEMINI_API_KEY=GEMINI_API_KEY:latest
```

## 4. Compilar el APK apuntando a tu backend desplegado
Sin exponer URLs ni claves al usuario final en la app, compila el APK pasando tu URL de producción:
```bash
gradle :app:assembleDebug -PVIDACONTIGO_BACKEND_URL=https://tu-backend.onrender.com
```
(Si no se pasa, por defecto apunta a `http://10.0.2.2:8787` para pruebas locales con el emulador Android).

## 5. Costes y cuotas recomendados
- **Gemini API**: configura cuotas y alertas de presupuesto en Google Cloud Console (`projects/1085902999488`). La app envía solo los últimos turnos, resúmenes mínimos de herramientas y resuelve localmente acciones directas sin consumir tokens innecesarios.
- **Google Maps / Places API**: si activas `GOOGLE_MAPS_API_KEY`, restringe la clave por IP de servidor / API específica (`Places API (New)`), establece límite diario de peticiones y alerta de facturación. Places API tiene uso gratuito mensual limitado según el nivel vigente de Google Maps Platform; no es ilimitado.
