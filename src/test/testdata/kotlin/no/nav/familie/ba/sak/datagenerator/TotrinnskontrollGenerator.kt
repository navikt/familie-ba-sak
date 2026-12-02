package no.nav.familie.ba.sak.datagenerator

import no.nav.familie.ba.sak.kjerne.behandling.domene.Behandling
import no.nav.familie.ba.sak.kjerne.totrinnskontroll.domene.Totrinnskontroll

fun lagTotrinnskontroll(
    behandling: Behandling = lagBehandling(),
    saksbehandler: String = "Saksbehandler Saksbehandlersen",
    saksbehandlerId: String = "Z123456",
    beslutter: String? = null,
    beslutterId: String? = null,
    godkjent: Boolean = false,
) = Totrinnskontroll(
    behandling = behandling,
    saksbehandler = saksbehandler,
    saksbehandlerId = saksbehandlerId,
    beslutter = beslutter,
    beslutterId = beslutterId,
    godkjent = godkjent,
)
