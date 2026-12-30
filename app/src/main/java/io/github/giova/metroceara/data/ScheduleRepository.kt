package io.github.giova.metroceara.data

import android.content.Context
import android.database.Cursor

private val PRACA = Regex("\\bPraca\\b")

/** Consultas de leitura sobre o banco de horários em uso (baixado ou embarcado). */
class ScheduleRepository(context: Context) {

    private val app = context.applicationContext

    private val opened = MetroforDatabase.open(context)
    private val db = opened.first

    /** De onde vêm os horários deste repositório. */
    val source: ScheduleSource = opened.second

    /** A grade provável de amanhã, ou `null` se não há como saber (ou amanhã é domingo). */
    private val tomorrowDb = MetroforDatabase.openTomorrow(context)

    /** Amanhã é domingo: o próximo dia com metrô é a segunda, um dia útil. */
    private val tomorrowIsSunday = ScheduleStore.tomorrowType() == DayType.SUNDAY
    private val mondayDb = if (tomorrowIsSunday) {
        MetroforDatabase.openForecast(
            context, ScheduleStore.dayAfterTomorrow(), DayType.WEEKDAY,
            commonGrade = ScheduleStore.commonGrade(ScheduleStore.dayAfterTomorrow()),
        )
    } else {
        null
    }

    fun routes(): List<Route> = routesIn(db)

    private fun routesIn(db: android.database.sqlite.SQLiteDatabase): List<Route> = db.rawQuery(
        """
        SELECT route_id, name, description, color
        FROM route
        ORDER BY sort_order
        """.trimIndent(),
        null,
    ).map(::routeOf)

    /** Todas as linhas, também as que a grade de hoje não traz (o VLT Aeroporto, no sábado). */
    fun routesAnyDay(): List<Route> = (routesIn(bundledDb) + routes()).distinctBy { it.id }

    fun route(id: String): Route? = db.rawQuery(
        "SELECT route_id, name, description, color FROM route WHERE route_id = ?",
        arrayOf(id),
    ).map(::routeOf).firstOrNull()

    /** A cor vem do mapa oficial (regras.json "cores") quando há; senão, do GTFS. */
    private fun routeOf(c: Cursor) =
        Route(c.getString(0), c.getString(1), c.getString(2), Regras.current.lineColor(c.getString(1), c.getString(3)))

    fun stop(id: String): Stop? = db.rawQuery(
        "SELECT stop_id, name FROM stop WHERE stop_id = ?",
        arrayOf(id),
    ).map { Stop(it.getString(0), StationNames.official(it.getString(1)), seq = 0) }.firstOrNull()

    fun stationCount(routeId: String): Int = db.rawQuery(
        "SELECT COUNT(DISTINCT stop_id) FROM route_stop WHERE route_id = ?",
        arrayOf(routeId),
    ).map { it.getInt(0) }.firstOrNull() ?: 0

    fun directions(routeId: String): List<Direction> = db.rawQuery(
        """
        SELECT direction_id, headsign
        FROM direction
        WHERE route_id = ?
        ORDER BY direction_id
        """.trimIndent(),
        arrayOf(routeId),
    ).map { Direction(it.getInt(0), it.getString(1)) }

    /**
     * Os sentidos em que dá para embarcar em [stopId]: o que termina ali só tem
     * chegadas e fica de fora (a não ser que seja o único). Se a grade do dia só
     * traz um sentido (Linha Norte de Sobral, nos dias úteis), a volta entra sem
     * horários, para a tela dizer que o Metrofor não a publicou em vez de sumir com ela.
     */
    fun boardingDirections(stopId: String, routeId: String): List<Direction> {
        val listed = directions(routeId)
        val missing = listed.singleOrNull()?.let { only ->
            stops(routeId, only.id).takeIf { it.size >= 2 && it.first().id != stopId }
                ?.let { Direction(1 - only.id, it.first().name, published = false) }
        }
        // Pelo número do sentido: o 0 fica sempre à esquerda no trilho das abas.
        return (listed.filterNot { endsAt(stopId, routeId, it.id) } + listOfNotNull(missing)).ifEmpty { listed }
            .sortedBy { it.id }
    }

    /** Estações na ordem em que [routeId] as percorre no sentido [directionId]. */
    fun stops(routeId: String, directionId: Int): List<Stop> = stopsIn(db, routeId, directionId)

    private fun stopsIn(db: android.database.sqlite.SQLiteDatabase, routeId: String, directionId: Int): List<Stop> = db.rawQuery(
        """
        SELECT s.stop_id, s.name, rs.seq
        FROM route_stop rs
        JOIN stop s ON s.stop_id = rs.stop_id
        WHERE rs.route_id = ? AND rs.direction_id = ?
        ORDER BY rs.seq
        """.trimIndent(),
        arrayOf(routeId, directionId.toString()),
    ).map { Stop(it.getString(0), StationNames.official(it.getString(1)), it.getInt(2)) }

    /**
     * Por onde passa [direction] a partir de [stopId]. O sentido que o Metrofor
     * não publicou hoje não tem estações na grade: é o outro, ao contrário.
     */
    fun via(stopId: String, routeId: String, direction: Direction): DirectionVia? {
        val stops = stops(routeId, direction.id).ifEmpty {
            if (direction.published) emptyList() else stops(routeId, 1 - direction.id).reversed()
        }
        return directionVia(stops, stopId)
    }

    /**
     * Todas as partidas do dia, em minutos desde a meia-noite, já ordenadas.
     * Num domingo sem operação anunciada, nenhuma ([isSundayWithoutService]).
     */
    fun departures(stopId: String, routeId: String, directionId: Int): List<Int> =
        if (isSundayWithoutService()) emptyList() else departuresIn(db, stopId, routeId, directionId)

    /**
     * As partidas de amanhã, pela grade do tipo de dia de amanhã — e não a de
     * hoje repetida, que num dia especial (eleição) daria horário errado.
     * `null` quando não há grade para saber.
     */
    fun departuresTomorrow(stopId: String, routeId: String, directionId: Int): List<Int>? =
        tomorrowDb?.let { departuresIn(it, stopId, routeId, directionId) }

    /** O último horário de hoje e o primeiro do próximo dia com metrô, para quando hoje acabou. */
    fun dayEnd(stopId: String, routeId: String, directionId: Int): DayEnd {
        val routeName = route(routeId)?.name
        // Linha parada hoje: não houve "último de hoje".
        val stoppedToday = routeName?.let { Regras.current.stopped(ScheduleStore.today(), it) } == true
        val last = if (stoppedToday) null else departures(stopId, routeId, directionId).lastOrNull()
        val nextDate = if (tomorrowIsSunday) ScheduleStore.dayAfterTomorrow() else ScheduleStore.tomorrow()
        // Linha parada no próximo dia (Natal, Ano-Novo, sábado sem VLT no interior): não é "horário
        // especial", é "não circula", e diz quando volta (25/12/2026).
        val stoppedNext = routeName?.let { Regras.current.stopped(nextDate, it) } == true
        val nextDb = if (tomorrowIsSunday) mondayDb else tomorrowDb
        val next = if (stoppedNext) null else nextDb?.let { departuresIn(it, stopId, routeId, directionId).firstOrNull() }
        // Aviso que mantém a grade comum (escala 5x2) não é horário especial para quem roda.
        val special = !stoppedNext && ScheduleStore.isSpecial(nextDate) && !ScheduleStore.commonGrade(nextDate)
        // A grade do próximo dia não tem a linha (sexta à noite, o VLT Aeroporto): também não circula.
        val offNext = !stoppedNext && !special && next == null && nextDb != null && !hasTrips(nextDb, routeId)
        val nextStopped = if (stoppedNext || offNext) stopReturn(stopId, routeId, from = if (tomorrowIsSunday) 3 else 2) else null
        // Domingo com operação anunciada (ENEM, eleição) e esta linha rodando: ele vem antes da segunda.
        val sunday = ScheduleStore.tomorrow()
        val sundaySpecial = tomorrowIsSunday && ScheduleStore.isSpecial(sunday) &&
            routeName?.let { Regras.current.stopped(sunday, it) } != true
        val sundayHours = if (sundaySpecial) routeName?.let { Regras.current.operationHours(sunday, it) } else null
        return DayEnd(last, next, tomorrowIsSunday, special, sundaySpecial, sundayHours, nextStopped)
    }

    /**
     * Como a linha volta em [stopId] na segunda: serve no domingo e na véspera dele,
     * quando amanhã é domingo.
     */
    fun mondayReturn(stopId: String, routeId: String): MondayReturn {
        val date = if (tomorrowIsSunday) ScheduleStore.dayAfterTomorrow() else ScheduleStore.tomorrow()
        val first = (if (tomorrowIsSunday) mondayDb else tomorrowDb)?.let { monday ->
            boardingDirections(stopId, routeId).mapNotNull { departuresIn(monday, stopId, routeId, it.id).firstOrNull() }.minOrNull()
        }
        val stopped = route(routeId)?.let { Regras.current.stopped(date, it.name) } == true
        return mondayReturn(stopped, ScheduleStore.isSpecial(date) && !ScheduleStore.commonGrade(date), first)
    }

    /**
     * Linha parada hoje: o primeiro dia, nos próximos 7, em que ela roda em [stopId], e a
     * primeira partida dele. Pula domingo sem operação e dia em que o aviso também a para.
     */
    fun stopReturn(stopId: String, routeId: String, from: Int = 1): StopReturn {
        val name = route(routeId)?.name ?: return StopReturn.Unknown
        for (ahead in from..(from + 6)) {
            val date = ScheduleStore.daysAhead(ahead)
            val type = ScheduleStore.typeAhead(ahead)
            val op = Regras.current.operations[date]
            if (type == DayType.SUNDAY && op == null) continue
            if (Regras.current.stopped(date, name)) continue
            val common = op?.othersAsUsual == true
            if (ScheduleStore.isSpecial(date) && !common) return StopReturn.Special(ahead, date)
            // Sem grade prevista para esse tipo de dia (sábado nunca baixado): diz o dia, sem a hora.
            val forecastDb = MetroforDatabase.openForecast(app, date, type, commonGrade = common) ?: return StopReturn.Day(ahead, date)
            // Não fechar: o mesmo banco aberto é compartilhado com o resto do app (fechar derrubava
            // a tela da estação, visto no emulador em 25/12/2026).
            val first = boardingDirections(stopId, routeId)
                .mapNotNull { departuresIn(forecastDb, stopId, routeId, it.id).firstOrNull() }.minOrNull()
                // Linha fora da grade de hoje (o VLT Aeroporto, no sábado): os sentidos vêm da do dia.
                // Sem contar a chegada no fim da viagem (no Aeroporto, o VLT chega 07:10 e sai 07:15).
                ?: forecastDb.rawQuery(
                    """
                    SELECT MIN(a.minutes) FROM departure a
                    WHERE a.stop_id = ? AND a.route_id = ?
                      AND a.minutes < (SELECT MAX(b.minutes) FROM departure b WHERE b.trip_id = a.trip_id AND b.route_id = a.route_id)
                    """.trimIndent(), arrayOf(stopId, routeId))
                    .use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getInt(0) else null }
            // A grade desse tipo de dia não tem a linha (o VLT Aeroporto, no sábado): não volta nele.
            if (first == null && !hasTrips(forecastDb, routeId)) continue
            return first?.let { StopReturn.At(ahead, date, it) } ?: StopReturn.Day(ahead, date)
        }
        return StopReturn.Unknown
    }

    /** "A semana" e quando o metrô volta, pelos avisos e pelas grades comuns de dia útil e de sábado. */
    fun weekPlan(): WeekPlan {
        fun common(type: DayType) = MetroforDatabase.openCommon(app, type)?.let(::CommonDb)
        return WeekPlan(Regras.current.operations, common(DayType.WEEKDAY), common(DayType.SATURDAY), Regras.current.calendar)
    }

    /** As partidas de um dia comum; guardadas, porque a semana as pede várias vezes. */
    private inner class CommonDb(private val db: android.database.sqlite.SQLiteDatabase) : WeekPlan.CommonGrade {
        private val read = java.util.concurrent.ConcurrentHashMap<Pair<String, String?>, Map<Int, List<Int>>>()

        override fun departures(routeId: String, stopId: String?): Map<Int, List<Int>> = read.getOrPut(routeId to stopId) {
            db.rawQuery("SELECT direction_id FROM direction WHERE route_id = ?", arrayOf(routeId)).map { it.getInt(0) }
                .mapNotNull { direction ->
                    val stops = stopsIn(db, routeId, direction)
                    // Quem termina na estação só tem chegadas nela.
                    val from = (stopId ?: stops.firstOrNull()?.id)?.takeIf { it != stops.lastOrNull()?.id } ?: return@mapNotNull null
                    direction to departuresIn(db, from, routeId, direction)
                }.toMap()
        }
    }

    /** O próximo dia com metrô para uma viagem pelas linhas [routeIds] (ver [ServiceDay]). */
    fun nextServiceDay(routeIds: Collection<String>): ServiceDay {
        val names = routeIds.mapNotNull { route(it)?.name }
        for (ahead in 1..7) {
            val date = ScheduleStore.daysAhead(ahead)
            val type = ScheduleStore.typeAhead(ahead)
            val op = Regras.current.operations[date]
            if (type == DayType.SUNDAY && op == null) continue
            if (names.any { Regras.current.stopped(date, it) }) continue
            val common = ScheduleStore.commonGrade(date)
            if (ScheduleStore.isSpecial(date) && !common) return ServiceDay.Special(ahead, date, op?.link)
            // Não fechar: o banco aberto é compartilhado com o resto do app.
            val forecastDb = MetroforDatabase.openForecast(app, date, type, commonGrade = common) ?: return ServiceDay.Unknown(ahead, date)
            if (routeIds.any { !hasTrips(forecastDb, it) }) continue
            return ServiceDay.Forecast(ahead, date, forecastDb, timetableOf(forecastDb))
        }
        return ServiceDay.None
    }

    /** Os horários de uma viagem por estação, na grade [db] de outro dia ([nextServiceDay]). */
    fun tripTimesIn(db: android.database.sqlite.SQLiteDatabase, tripId: String, routeId: String): Map<String, Int> = db.rawQuery(
        "SELECT stop_id, minutes FROM departure WHERE trip_id = ? AND route_id = ?",
        arrayOf(tripId, routeId),
    ).map { it.getString(0) to it.getInt(1) }.toMap()

    /**
     * A grade de hoje não tem viagem nenhuma da linha (o VLT Aeroporto, no sábado): ela não
     * opera hoje, mesmo sem aviso. Domingo sem operação já tem o aviso dele.
     */
    fun offToday(routeId: String): Boolean = !isSundayWithoutService() && !hasTrips(db, routeId)

    private fun hasTrips(db: android.database.sqlite.SQLiteDatabase, routeId: String): Boolean =
        db.rawQuery("SELECT 1 FROM departure WHERE route_id = ? LIMIT 1", arrayOf(routeId)).use { it.moveToFirst() }

    private fun departuresIn(
        db: android.database.sqlite.SQLiteDatabase,
        stopId: String,
        routeId: String,
        directionId: Int,
    ): List<Int> = db.rawQuery(
        """
        SELECT minutes
        FROM departure
        WHERE stop_id = ? AND route_id = ? AND direction_id = ?
        ORDER BY minutes
        """.trimIndent(),
        arrayOf(stopId, routeId, directionId.toString()),
    ).map { it.getInt(0) }

    /**
     * Viagem que sai de [stopId] na primeira partida a partir de [fromMinutes]:
     * o id e o horário programado em cada estação. `null` se não há mais
     * viagem hoje.
     */
    fun nextTrip(stopId: String, routeId: String, directionId: Int, fromMinutes: Int): Pair<String, Map<String, Int>>? {
        val tripId = db.rawQuery(
            """
            SELECT trip_id FROM departure
            WHERE stop_id = ? AND route_id = ? AND direction_id = ? AND minutes >= ?
            ORDER BY minutes LIMIT 1
            """.trimIndent(),
            arrayOf(stopId, routeId, directionId.toString(), fromMinutes.toString()),
        ).map { it.getString(0) }.firstOrNull() ?: return null
        val times = db.rawQuery(
            "SELECT stop_id, minutes FROM departure WHERE trip_id = ? AND route_id = ?",
            arrayOf(tripId, routeId),
        ).map { it.getString(0) to it.getInt(1) }.toMap()
        return tripId to times
    }

    /**
     * As estações de [fromId] até [toId] no sentido dado, com o horário de um
     * trem ([times]) em cada uma: o trecho que o modo viagem acompanha.
     */
    fun tripStops(routeId: String, directionId: Int, fromId: String, toId: String, times: Map<String, Int>): List<TripStop>? {
        val coords = stations().filter { it.routeId == routeId }.associateBy { it.stopId }
        val path = stops(routeId, directionId).dropWhile { it.id != fromId }
        val end = path.indexOfFirst { it.id == toId }
        if (path.isEmpty() || end < 0) return null
        return path.take(end + 1).map { stop ->
            val station = coords[stop.id] ?: return null
            val time = times[stop.id] ?: return null
            val underground = Regras.current.station(stop.id, stop.name)?.underground == true
            TripStop(stop.id, stop.name, station.lat, station.lon, time, underground)
        }
    }

    /**
     * Os horários de uma viagem, por estação (para montar o trecho de um roteiro).
     * [tomorrow]: a viagem é da grade de amanhã ([timetableTomorrow]).
     */
    fun tripTimes(tripId: String, routeId: String, tomorrow: Boolean = false): Map<String, Int> =
        ((if (tomorrow) tomorrowDb else db) ?: return emptyMap()).rawQuery(
            "SELECT stop_id, minutes FROM departure WHERE trip_id = ? AND route_id = ?",
            arrayOf(tripId, routeId),
        ).map { it.getString(0) to it.getInt(1) }.toMap()

    /** [leg] conferido na grade aberta agora ([matching]); `null` se ela não tem mais esse metrô nem outro depois. */
    fun current(leg: ItineraryLeg): ItineraryLeg? =
        timetable.trips(leg.routeId, leg.fromStop, leg.toStop).matching(leg)
            ?.let { leg.copy(tripId = it.tripId, departure = it.departure, arrival = it.arrival) }

    /** A grade do dia vista pelo [Router]: viagens que passam por uma estação e depois por outra. */
    val timetable = timetableOf(db)

    /**
     * A grade de amanhã vista pelo [Router] (no domingo, a de segunda), para o
     * roteiro de consulta quando hoje não há metrô. `null` sem grade para saber.
     */
    val timetableTomorrow: Timetable? = tomorrowDb?.let(::timetableOf)

    private fun timetableOf(db: android.database.sqlite.SQLiteDatabase) = object : Timetable {
        override fun trips(routeId: String, fromStop: String, toStop: String): List<LegTrip> = db.rawQuery(
            """
            SELECT a.trip_id, a.direction_id, a.minutes, b.minutes
            FROM departure a
            JOIN departure b ON b.trip_id = a.trip_id AND b.route_id = a.route_id AND b.stop_id = ?
            WHERE a.route_id = ? AND a.stop_id = ? AND b.minutes > a.minutes
            ORDER BY a.minutes
            """.trimIndent(),
            arrayOf(toStop, routeId, fromStop),
        ).map { LegTrip(it.getString(0), it.getInt(1), it.getInt(2), it.getInt(3)) }
    }

    /**
     * Onde dá para trocar de linha: as integrações do regras.json (tabela
     * transfer) e a estação que serve duas linhas (Campo dos Velhos, em Sobral),
     * onde a troca é na mesma plataforma.
     */
    /**
     * As integrações entre linhas. Somadas às do banco do APK: uma linha fora da grade de hoje
     * (o VLT Aeroporto, no sábado) continua ligada às outras, para planejar a segunda.
     */
    fun transferLinks(): List<TransferLink> = (transferLinksIn(db) + transferLinksIn(bundledDb)).distinct()

    /** O banco do APK: estações e integrações das linhas que a grade de hoje não traz. */
    private val bundledDb by lazy { MetroforDatabase.openBundled(app) }

    /**
     * As estações para planejar, de todas as linhas: as da grade de hoje e, das linhas que
     * ela não traz (o VLT Aeroporto, no sábado), as do banco do APK.
     */
    fun stationsAnyDay(): List<Station> {
        val today = stations()
        val routes = today.map { it.routeId }.toSet()
        return today + stationsIn(bundledDb).filter { it.routeId !in routes }
    }

    /** As estações da linha no sentido mais longo, para a lista de destinos; fora da grade de hoje, as do APK. */
    fun lineStopsAnyDay(routeId: String): List<Stop> {
        fun longest(d: android.database.sqlite.SQLiteDatabase) = d.rawQuery(
            "SELECT direction_id FROM direction WHERE route_id = ?", arrayOf(routeId),
        ).map { it.getInt(0) }.map { stopsIn(d, routeId, it) }.maxByOrNull { it.size }.orEmpty()
        return longest(db).ifEmpty { longest(bundledDb) }
    }

    /** O destino de um sentido; da linha fora da grade de hoje, pelo banco do APK. */
    fun headsignAnyDay(routeId: String, directionId: Int): String {
        fun inDb(d: android.database.sqlite.SQLiteDatabase) = d.rawQuery(
            "SELECT headsign FROM direction WHERE route_id = ? AND direction_id = ?", arrayOf(routeId, directionId.toString()),
        ).map { it.getString(0) }.firstOrNull()
        return inDb(db) ?: inDb(bundledDb).orEmpty()
    }

    private fun transferLinksIn(db: android.database.sqlite.SQLiteDatabase): List<TransferLink> {
        val routesOf = db.rawQuery("SELECT DISTINCT stop_id, route_id FROM route_stop", null)
            .map { it.getString(0) to it.getString(1) }
            .groupBy({ it.first }, { it.second })
        val declared = db.rawQuery("SELECT from_stop_id, to_stop_id, walk_minutes FROM transfer", null)
            .map { Triple(it.getString(0), it.getString(1), it.getInt(2)) }
            .flatMap { (from, to, walk) ->
                routesOf[from].orEmpty().flatMap { a ->
                    routesOf[to].orEmpty().filter { it != a }.map { b -> TransferLink(a, from, b, to, walk) }
                }
            }
        val shared = routesOf.filterValues { it.size > 1 }.flatMap { (stop, routes) ->
            routes.flatMap { a -> routes.filter { it != a }.map { b -> TransferLink(a, stop, b, stop, SAME_PLATFORM_MINUTES) } }
        }
        return declared + shared
    }

    /**
     * Baldeações a partir de [stopId]: a estação da outra linha, o tempo a pé e
     * os sentidos em que dá para **partir** de lá — nos terminais, o sentido que
     * termina na própria estação é só chegada e fica de fora.
     */
    fun transfersFrom(stopId: String): List<TransferTarget> = db.rawQuery(
        """
        SELECT t.to_stop_id, s.name, t.walk_minutes, rs.route_id, r.name, r.color, rs.direction_id, d.headsign,
               f.name
        FROM transfer t
        JOIN stop s ON s.stop_id = t.to_stop_id
        JOIN stop f ON f.stop_id = t.from_stop_id
        JOIN route_stop rs ON rs.stop_id = t.to_stop_id
        JOIN route r ON r.route_id = rs.route_id
        JOIN direction d ON d.route_id = rs.route_id AND d.direction_id = rs.direction_id
        WHERE t.from_stop_id = ?
          AND rs.seq < (SELECT MAX(x.seq) FROM route_stop x
                        WHERE x.route_id = rs.route_id AND x.direction_id = rs.direction_id)
        ORDER BY r.sort_order, rs.direction_id
        """.trimIndent(),
        arrayOf(stopId),
    ).map {
        TransferTarget(
            stopId = it.getString(0),
            stopName = StationNames.official(it.getString(1)),
            walkMinutes = it.getInt(2),
            routeId = it.getString(3),
            routeName = it.getString(4),
            routeColor = Regras.current.lineColor(it.getString(4), it.getString(5)),
            direction = Direction(it.getInt(6), it.getString(7)),
            fare = transferRule(it.getString(8), it.getString(1)),
        )
    }

    /**
     * Se o sentido termina nesta estação (ela é o terminal dele): ali o
     * "sentido" só tem chegadas, nenhuma partida que sirva a quem embarca.
     */
    fun endsAt(stopId: String, routeId: String, directionId: Int): Boolean = db.rawQuery(
        """
        SELECT stop_id FROM route_stop
        WHERE route_id = ? AND direction_id = ?
        ORDER BY seq DESC LIMIT 1
        """.trimIndent(),
        arrayOf(routeId, directionId.toString()),
    ).map { it.getString(0) }.firstOrNull() == stopId

    /**
     * Todas as combinações estação/linha, para a busca da mais próxima. A posição
     * vem do GTFS, a não ser que regras.json a corrija (Sobral e a Escola do Cariri).
     */
    fun stations(): List<Station> = stationsIn(db)

    private fun stationsIn(db: android.database.sqlite.SQLiteDatabase): List<Station> = db.rawQuery(
        """
        SELECT s.stop_id, s.name, s.lat, s.lon, r.route_id, r.name, r.color
        FROM route_stop rs
        JOIN stop s ON s.stop_id = rs.stop_id
        JOIN route r ON r.route_id = rs.route_id
        GROUP BY s.stop_id, r.route_id
        ORDER BY r.sort_order
        """.trimIndent(),
        null,
    ).map {
        val fix = Regras.current.station(it.getString(0), it.getString(1))
        Station(
            stopId = it.getString(0),
            stopName = StationNames.official(it.getString(1)),
            lat = fix?.lat ?: it.getDouble(2),
            lon = fix?.lon ?: it.getDouble(3),
            routeId = it.getString(4),
            routeName = it.getString(5),
            routeColor = Regras.current.lineColor(it.getString(5), it.getString(6)),
        )
    }

    fun station(stopId: String, routeId: String): Station? =
        stations().firstOrNull { it.stopId == stopId && it.routeId == routeId }

    fun bikeStations(): List<BikeStation> = db.rawQuery(
        "SELECT number, name, district, slots, lat, lon FROM bike_station",
        null,
    ).map {
        BikeStation(
            number = it.getInt(0),
            // O portal da Prefeitura escreve quase todas as praças sem cedilha.
            name = it.getString(1).replace(PRACA, "Praça"),
            district = it.getString(2),
            slots = it.getInt(3),
            lat = it.getDouble(4),
            lon = it.getDouble(5),
        )
    }

    fun meta(key: String): String? = db.rawQuery(
        "SELECT value FROM meta WHERE key = ?",
        arrayOf(key),
    ).map { it.getString(0) }.firstOrNull()

    private companion object {
        /** Trocar de linha na mesma estação ainda leva um minuto. */
        const val SAME_PLATFORM_MINUTES = 1
    }

    private fun <T> Cursor.map(read: (Cursor) -> T): List<T> = use { cursor ->
        buildList(cursor.count) {
            while (cursor.moveToNext()) add(read(cursor))
        }
    }
}
