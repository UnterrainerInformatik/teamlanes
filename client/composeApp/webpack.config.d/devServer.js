// Dev server on :8080 (registered as redirect URI of client cms-kanban); the backend runs with
// `./mvnw quarkus:dev` on :8081. /api and /q go to the backend, so the browser sees one origin as in production.
// compress: false keeps the event stream (text/event-stream) unbuffered.
config.devServer = Object.assign({}, config.devServer, {
    port: 8080,
    compress: false,
    historyApiFallback: true,
    proxy: [
        {
            context: ['/api', '/q'],
            target: 'http://localhost:8081',
            changeOrigin: false,
            headers: { 'X-Accel-Buffering': 'no' },
        },
    ],
});
