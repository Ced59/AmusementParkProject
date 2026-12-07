package apf.mobile.domain

data class Park(val id: String, val name: String, val city: String?, val countryCode: String?) {
    val location: String get() = listOfNotNull(city?.takeIf { it.isNotBlank() }, countryCode?.takeIf { it.isNotBlank() }).joinToString(" · ")
}
data class ParkPage(val parks: List<Park>, val page: Int, val totalPages: Int?)
data class ParkDetail(val park: Park, val attractions: Int?, val shows: Int?, val restaurants: Int?, val shops: Int?)
