package no.nav.familie.ba.sak.kjerne.brev.mottaker

import no.nav.familie.ba.sak.common.FunksjonellFeil
import no.nav.familie.ba.sak.kjerne.brev.domene.ManuellBrevmottaker

object BrevmottakerRegistreringValidering {
    private const val MAKS_LENGDE_NAVN_OG_ADRESSE = 80
    private const val MAKS_LENGDE_POSTSTED = 50
    private val norskPostnummerRegex = Regex("[0-9]{4}")

    fun validerFelter(brevmottaker: ManuellBrevmottaker) {
        if (brevmottaker.navn.isBlank() || brevmottaker.navn.length > MAKS_LENGDE_NAVN_OG_ADRESSE) {
            throw FunksjonellFeil("Navn må fylles ut og kan ikke være lengre enn 80 tegn.")
        }
        if (brevmottaker.adresselinje1.isBlank() || brevmottaker.adresselinje1.length > MAKS_LENGDE_NAVN_OG_ADRESSE) {
            throw FunksjonellFeil("Adresselinje 1 må fylles ut og kan ikke være lengre enn 80 tegn.")
        }
        if ((brevmottaker.adresselinje2?.length ?: 0) > MAKS_LENGDE_NAVN_OG_ADRESSE) {
            throw FunksjonellFeil("Adresselinje 2 kan ikke være lengre enn 80 tegn.")
        }
        if (brevmottaker.landkode.isBlank() || brevmottaker.landkode.length != 2 || brevmottaker.landkode == "XU") {
            throw FunksjonellFeil("Landkode må bestå av to tegn og kan ikke være XU.")
        }
        if (brevmottaker.type == MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE && brevmottaker.landkode == "NO") {
            throw FunksjonellFeil("Bruker med utenlandsk adresse kan ikke ha norsk landkode.")
        }

        if (brevmottaker.landkode == "NO") {
            if (!norskPostnummerRegex.matches(brevmottaker.postnummer)) {
                throw FunksjonellFeil("Postnummer for norske adresser må bestå av fire sifre.")
            }
            if (brevmottaker.poststed.isBlank() || brevmottaker.poststed.length > MAKS_LENGDE_POSTSTED) {
                throw FunksjonellFeil("Poststed må fylles ut og kan ikke være lengre enn 50 tegn.")
            }
        } else if (brevmottaker.postnummer.isNotEmpty() || brevmottaker.poststed.isNotEmpty()) {
            throw FunksjonellFeil("Postnummer og poststed kan ikke fylles ut for utenlandske adresser.")
        }
    }

    fun validerMottakerkombinasjon(
        mottakertyper: List<MottakerType>,
        tillatDødsbo: Boolean,
    ) {
        if (mottakertyper.size > 2) {
            throw FunksjonellFeil("Det kan maksimalt registreres to brevmottakere.")
        }
        if (mottakertyper.distinct().size != mottakertyper.size) {
            throw FunksjonellFeil("Samme mottakertype kan ikke registreres flere ganger.")
        }
        if (MottakerType.DØDSBO in mottakertyper) {
            if (!tillatDødsbo) {
                throw FunksjonellFeil("Dødsbo kan ikke registreres som brevmottaker på fagsak.")
            }
            if (mottakertyper.size != 1) {
                throw FunksjonellFeil("Dødsbo kan ikke kombineres med andre brevmottakere.")
            }
            return
        }
        if (mottakertyper.size <= 1) return

        val gyldigKombinasjon =
            mottakertyper.contains(MottakerType.BRUKER_MED_UTENLANDSK_ADRESSE) &&
                mottakertyper.any { it == MottakerType.FULLMEKTIG || it == MottakerType.VERGE }
        if (!gyldigKombinasjon) {
            throw FunksjonellFeil(
                "Bruker med utenlandsk adresse kan kombineres med enten fullmektig eller verge. Andre kombinasjoner er ikke tillatt.",
            )
        }
    }

    fun validerFagsakMottakere(brevmottakere: List<ManuellBrevmottaker>) {
        brevmottakere.forEach(::validerFelter)
        validerMottakerkombinasjon(brevmottakere.map { it.type }, tillatDødsbo = false)
    }
}
