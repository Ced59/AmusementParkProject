package apf.mobile.presentation.designsystem.components

import apf.mobile.resources.*
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource

/**
 * Localized display label for a public park-item category or type wire
 * value (the 9 `ParkItemCategoryDto` categories and the 31
 * `ParkItemTypeDto` types). Contract identifiers stay internal; display
 * is localized in 8 languages. Unknown future values fall back to the
 * generic "other" label instead of leaking the raw wire value.
 *
 * IMP-037: the mapping was born with the offline pilot catalogue
 * (`pilotKindLabel`, IMP-022) and is shared since this lot by the online
 * park page, the item page and the standalone page — the translation of
 * the 31 type labels explicitly deferred from IMP-035 to IMP-037.
 */
@Composable
internal fun itemKindLabel(identifier: String): String = stringResource(when (identifier) {
        "Attraction" -> Res.string.pilot_kind_attraction
        "Restaurant" -> Res.string.pilot_kind_restaurant
        "Hotel" -> Res.string.pilot_kind_hotel
        "Animal" -> Res.string.pilot_kind_animal
        "Show" -> Res.string.pilot_kind_show
        "Shop" -> Res.string.pilot_kind_shop
        "Service" -> Res.string.pilot_kind_service
        "Transport" -> Res.string.pilot_kind_transport
        "Other" -> Res.string.pilot_kind_other
        "RollerCoaster" -> Res.string.pilot_kind_roller_coaster
        "WaterRide" -> Res.string.pilot_kind_water_ride
        "FlatRide" -> Res.string.pilot_kind_flat_ride
        "DarkRide" -> Res.string.pilot_kind_dark_ride
        "FamilyRide" -> Res.string.pilot_kind_family_ride
        "ThrillRide" -> Res.string.pilot_kind_thrill_ride
        "TransportRide" -> Res.string.pilot_kind_transport_ride
        "WalkThrough" -> Res.string.pilot_kind_walk_through
        "Playground" -> Res.string.pilot_kind_playground
        "InteractiveExperience" -> Res.string.pilot_kind_interactive_experience
        "ObservationRide" -> Res.string.pilot_kind_observation_ride
        "AnimalExhibit" -> Res.string.pilot_kind_animal_exhibit
        "Snack" -> Res.string.pilot_kind_snack
        "Game" -> Res.string.pilot_kind_game
        "MeetAndGreet" -> Res.string.pilot_kind_meet_and_greet
        "Toilets" -> Res.string.pilot_kind_toilets
        "FirstAid" -> Res.string.pilot_kind_first_aid
        "Information" -> Res.string.pilot_kind_information
        "Locker" -> Res.string.pilot_kind_locker
        "Parking" -> Res.string.pilot_kind_parking
        "Station" -> Res.string.pilot_kind_station
        "Cinema" -> Res.string.pilot_kind_cinema
        "DropTower" -> Res.string.pilot_kind_drop_tower
        else -> Res.string.pilot_kind_other
    })
