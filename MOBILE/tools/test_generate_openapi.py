import unittest
from generate_catalog_models import generate


class GeneratorTests(unittest.TestCase):
    def fixture(self):
        def obj(**properties):
            return {"type": "object", "properties": properties}

        def ref(name):
            return {"$ref": "#/components/schemas/" + name}

        def operation(schema):
            return {"get": {"responses": {"200": {
                "content": {"application/json": {"schema": schema}}
            }}}}

        string = {"type": ["string", "null"]}
        integer = {"type": ["integer", "null"], "format": "int32"}
        number = {"type": ["number", "null"], "format": "double"}
        boolean = {"type": "boolean"}
        localized = {"type": "array", "items": ref("LocalizedTextDto")}
        park = obj(id=string, name=string, isVisible={"type": "boolean"},
                   city=string, countryCode=string,
                   openingDate={"type": ["string", "null"], "format": "date-time"},
                   type={"type": "string", "enum": ["ThemePark"]},
                   status=ref("ParkStatus"), audienceClassification=ref("ParkAudience"),
                   latitude={"type": "number", "format": "double"},
                   longitude={"type": "number", "format": "double"})
        map_point = obj(id=string, name=string, countryCode=string,
                        audienceClassification=ref("ParkAudience"), status=ref("ParkStatus"),
                        city=string, street=string, postalCode=string,
                        latitude={"type": "number", "format": "double"},
                        longitude={"type": "number", "format": "double"},
                        currentLogoImageId=string)
        hit = obj(originalId=string, category=string, resourceType=string, title=string,
                  subtitle=string, description=string, city=string, countryCode=string,
                  logoImageId=string, attractionCount=integer, parkStatus=ref("ParkStatus"),
                  parentParkId=string, parentParkName=string)
        standalone = obj(id=string, name=string, isVisible={"type": "boolean"},
                         type=ref("ParkItemTypeDto"), subtype=string, city=string,
                         countryCode=string, websiteUrl=string,
                         descriptions={"type": "array", "items": ref("LocalizedTextDto")})
        time_range = obj(opensAt=string, closesAt=string, closesNextDay=boolean,
                         lastAdmissionAt=string, lastAdmissionNextDay=boolean)
        day = obj(localDate=string, isClosed=boolean, isDefined=boolean,
                  labels=localized, reasons=localized,
                  timeRanges={"type": "array", "items": ref("ParkOpeningHoursTimeRangeDto")})
        rule = obj(daysOfWeek={"type": "array", "items": {"type": "string"}},
                   isClosed=boolean, labels=localized, reasons=localized,
                   timeRanges={"type": "array", "items": ref("ParkOpeningHoursTimeRangeDto")})
        hours = obj(parkId=string, timeZoneId=string, sourceUrl=string,
                    lastVerifiedAtUtc=string, fromDate=string, toDate=string,
                    firstDate=string, lastDate=string,
                    days={"type": "array", "items": ref("ParkOpeningHoursDayDto")},
                    weeklyRules={"type": "array", "items": ref("ParkOpeningHoursWeeklyRuleDto")})
        price_value = obj(mode=string, amount=number, minimumAmount=number,
                          maximumAmount=number)
        admission = obj(id=string, labels=localized, audienceCategory=string,
                        onlinePrice=ref("ParkPriceValueDto"), gatePrice=ref("ParkPriceValueDto"),
                        validFrom=string, validTo=string, purchaseUrl=string,
                        conditions=localized)
        annual_pass = obj(id=string, names=localized,
                          onlinePrice=ref("ParkPriceValueDto"), gatePrice=ref("ParkPriceValueDto"),
                          validFrom=string, validTo=string, purchaseUrl=string,
                          conditions=localized)
        parking_offer = obj(id=string, labels=localized,
                            onlinePrice=ref("ParkPriceValueDto"), gatePrice=ref("ParkPriceValueDto"),
                            validFrom=string, validTo=string, purchaseUrl=string,
                            conditions=localized)
        credit = obj(id=string, labels=localized, quantity=integer, unitCode=string,
                     prices=ref("ParkCreditOfferPricesDto"),
                     validFrom=string, validTo=string, purchaseUrl=string,
                     conditions=localized)
        pricing = obj(parkId=string, currencyCode=string, sourceUrl=string,
                      purchaseUrl=string, lastVerifiedAtUtc=string, notes=localized,
                      admissionOffers={"type": "array", "items": ref("ParkAdmissionPriceOfferDto")},
                      annualPasses={"type": "array", "items": ref("ParkAnnualPassOfferDto")},
                      parkingOffers={"type": "array", "items": ref("ParkParkingPriceOfferDto")},
                      creditOffers={"type": "array", "items": ref("ParkCreditOfferDto")})
        condition = obj(type=ref("AttractionAccessConditionTypeDto"), customTypeLabel=localized,
                        value=number, unit=ref("AttractionAccessConditionUnitDto"),
                        requiresAccompaniment={"type": ["boolean", "null"]},
                        minimumCompanionAge=integer, label=localized,
                        description=localized)
        details = obj(model=string, status=string, materialType=string,
                      seatingType=string, launchType=string, restraintType=string,
                      isLaunched={"type": ["boolean", "null"]},
                      openingDate={"type": ["string", "null"], "format": "date-time"},
                      closingDate={"type": ["string", "null"], "format": "date-time"},
                      openingDateText=string, closingDateText=string,
                      durationInSeconds=integer, capacityPerHour=integer,
                      heightInMeters=number, heightInFeet=number,
                      lengthInMeters=number, lengthInFeet=number,
                      speedInKmH=number, speedInMph=number,
                      dropInMeters=number, dropInFeet=number,
                      inversionCount=integer, trainCount=integer,
                      carsPerTrain=integer, ridersPerVehicle=integer,
                      hasSingleRider={"type": ["boolean", "null"]},
                      hasFastPass={"type": ["boolean", "null"]},
                      isAccessibleForReducedMobility={"type": ["boolean", "null"]},
                      isIndoor={"type": ["boolean", "null"]},
                      waterExposureLevel=ref("AttractionWaterExposureLevelDto"),
                      accessConditions={"type": "array", "items": ref("AttractionAccessConditionDto")})
        item = obj(id=string, parkId=string, name=string, isVisible=boolean,
                   category=ref("ParkItemCategoryDto"), type=ref("ParkItemTypeDto"),
                   subtype=string, descriptions=localized,
                   attractionDetails=ref("AttractionDetailsDto"), mainImageId=string)
        return {
            "paths": {
                "/api/Parks": operation(ref("Page")),
                "/api/Parks/{id}/detail-summary": operation(ref("Detail")),
                "/api/Search": operation(ref("SearchPage")),
                "/api/standalone-attractions/{id}": operation(ref("Standalone")),
                "/api/Parks/{parkId}/opening-hours": operation(ref("ParkOpeningHoursCalendarDto")),
                "/api/Parks/{parkId}/pricing": operation(ref("ParkPricingDto")),
                "/api/Park-items/{id}": operation(ref("ParkItemDto")),
                "/api/Park-items/park/{parkId}": operation(ref("ParkItemDtoPagedResponseDto")),
                "/api/Parks/geo-search": operation(ref("Page")),
                "/api/Parks/map-visible": operation({"type": "array", "items": ref("ParkMapPointDto")}),
            },
            "components": {"schemas": {
                "Park": park,
                "Page": obj(data={"type": "array", "items": ref("Park")},
                            pagination=ref("Pagination")),
                "Pagination": obj(totalPages=integer, currentPage=integer),
                "Detail": obj(park=ref("Park"), stats=ref("Stats"), mainImage=ref("ImageDto"),
                              hasCurrentPricing={"type": "boolean"}),
                "ImageDto": obj(id=string, altTexts=localized),
                "ParkOpeningHoursTimeRangeDto": time_range,
                "ParkOpeningHoursDayDto": day,
                "ParkOpeningHoursWeeklyRuleDto": rule,
                "ParkOpeningHoursCalendarDto": hours,
                "ParkPriceValueDto": price_value,
                "ParkAdmissionPriceOfferDto": admission,
                "ParkAnnualPassOfferDto": annual_pass,
                "ParkParkingPriceOfferDto": parking_offer,
                "ParkCreditOfferDto": credit,
                "ParkCreditOfferPricesDto": obj(onlinePrice=number, gatePrice=number),
                "ParkPricingDto": pricing,
                "AttractionAccessConditionDto": condition,
                "AttractionAccessConditionTypeDto": {"type": "string", "enum": ["MinHeight"]},
                "AttractionAccessConditionUnitDto": {"type": "string", "enum": ["Centimeter"]},
                "AttractionWaterExposureLevelDto": {"type": "string", "enum": ["None"]},
                "AttractionDetailsDto": details,
                "ParkItemCategoryDto": {"type": "string", "enum": ["Attraction"]},
                "ParkItemDto": item,
                "ParkMapPointDto": map_point,
                "ParkItemDtoPagedResponseDto": obj(data={"type": "array", "items": ref("ParkItemDto")},
                                pagination=ref("Pagination")),
                "Stats": obj(attractionCount=integer, showCount=integer,
                             restaurantCount=integer, shopCount=integer),
                "ParkStatus": {"type": "string", "enum": ["Operating"]},
                "ParkAudience": {"type": "string", "enum": ["International"]},
                "ParkItemTypeDto": {"type": "string", "enum": ["Attraction"]},
                "SearchPage": obj(data={"type": "array", "items": ref("SearchHit")},
                                  pagination=ref("Pagination")),
                "SearchHit": hit,
                "Standalone": standalone,
                "LocalizedTextDto": obj(languageCode={"type": "string"}, value=string),
            }}
        }

    def test_repeatable_models_and_safe_consumer_defaults(self):
        first = generate(self.fixture())
        self.assertEqual(first, generate(self.fixture()))
        self.assertIn("val isVisible: Boolean", first)
        self.assertIn("val city: String? = null", first)
        self.assertIn("val data: List<ParkDto>", first)
        self.assertIn("val attractionCount: Int? = null", first)
        self.assertIn("val status: String? = null", first)
        self.assertIn("val data: List<SearchHitDto>", first)
        self.assertIn("val websiteUrl: String? = null", first)
        self.assertIn("val descriptions: List<LocalizedTextDto> = emptyList()", first)
        self.assertIn("val mainImage: MainImageDto? = null", first)
        self.assertIn("val days: List<OpeningDayDto> = emptyList()", first)
        self.assertIn("val admissionOffers: List<AdmissionOfferDto> = emptyList()", first)
        self.assertIn("val creditOffers: List<CreditOfferDto>? = null", first)
        self.assertIn("val accessConditions: List<AccessConditionDto>? = null", first)
        self.assertIn("val data: List<ItemDto>", first)
        self.assertIn("val latitude: Double = 0.0", first)
        self.assertIn("internal data class MapPointDto", first)
        self.assertIn("val latitude: Double", first)

    def test_new_enum_value_keeps_wire_model_compatible(self):
        document = self.fixture()
        before = generate(document)
        document["components"]["schemas"]["Park"]["properties"]["type"]["enum"].append("FuturePark")
        self.assertEqual(before, generate(document))

    def test_missing_field_is_breaking(self):
        document = self.fixture()
        del document["components"]["schemas"]["Park"]["properties"]["id"]
        with self.assertRaises(KeyError):
            generate(document)

    def test_changed_type_is_breaking(self):
        document = self.fixture()
        document["components"]["schemas"]["Stats"]["properties"]["attractionCount"] = {"type": "string"}
        with self.assertRaises(ValueError):
            generate(document)

    def test_additive_field_does_not_change_models(self):
        document = self.fixture()
        before = generate(document)
        document["components"]["schemas"]["Park"]["properties"]["future"] = {"type": "string"}
        self.assertEqual(before, generate(document))


if __name__ == "__main__":
    unittest.main()
