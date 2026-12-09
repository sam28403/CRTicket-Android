package cc.samlab.ticket

internal fun TabletPageFixture.prepareEmptyStateResponses() {
    val assets = instrumentation.targetContext.assets
    val apiFile = assets.list("web/assets")!!.first { name ->
        name.endsWith(".js") && (name.startsWith("api-") || name.startsWith("index-")) &&
            assets.open("web/assets/$name").bufferedReader().use { it.readText().contains("X-CRTicket-Request") }
    }
    evaluate("""
        window.emptyStateSavedHistory = Object.fromEntries(
            ['crticket-train-query-history', 'crticket-station-query-history']
                .map(key => [key, localStorage.getItem(key)])
        );
        window.emptyStateMode = 'failure';
        window.emptyStateRequests = 0;
        window.emptyStateReady = false;
        import('https://appassets.androidplatform.net/assets/$apiFile').then(module => {
            const api = Object.values(module).find(value => value?.defaults?.withCredentials === true);
            api.defaults.adapter = async config => {
                let data = {success: true, stations: [], trains: []};
                if (['/station', '/llt-trains/detail', '/train-info'].includes(config.url)) {
                    window.emptyStateRequests++;
                    if (window.emptyStateMode === 'failure') throw new Error('Simulated query failure');
                    if (window.emptyStateMode === 'timeout') {
                        throw Object.assign(new Error('Simulated request timeout'), {code: 'ECONNABORTED'});
                    }
                    const stops = window.emptyStateMode === 'loaded' ? [
                        {no: '01', station: '测试始发站', departure: '09:00', isFirst: true},
                        {no: '02', station: '测试终到站', arrival: '13:28', isLast: true},
                    ] : [];
                    data = {
                        success: true, station: config.params.station,
                        train: config.params.train, date: config.params.date,
                        from: stops[0]?.station || '', to: stops[1]?.station || '',
                        total: 0, trains: [], stops, source: '路路通'
                    };
                }
                return {status: 200, statusText: 'OK', headers: {}, config, data};
            };
            window.emptyStateReady = true;
        });
    """.trimIndent())
    composeWaitForFixture()
}

private fun TabletPageFixture.composeWaitForFixture() {
    val deadline = System.nanoTime() + 10_000_000_000L
    while (evaluate("window.emptyStateReady") != "true") {
        check(System.nanoTime() < deadline) { "Query fixture did not load" }
        Thread.sleep(50)
    }
}

internal fun TabletPageFixture.restoreEmptyStateHistory() {
    evaluate("""
        Object.entries(window.emptyStateSavedHistory || {}).forEach(([key, value]) => {
            if (value === null) localStorage.removeItem(key);
            else localStorage.setItem(key, value);
        });
    """.trimIndent())
}
