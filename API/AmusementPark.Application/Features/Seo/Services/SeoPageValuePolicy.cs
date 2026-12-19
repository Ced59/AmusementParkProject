using System.Globalization;
using System.Text.RegularExpressions;
using AmusementPark.Core.Domain.History;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Localization;

namespace AmusementPark.Application.Features.Seo.Services;

/// <summary>
/// Centralise les seuils minimaux des pages publiques qui peuvent etre indexees.
/// Les memes seuils sont reproduits dans la politique frontend
/// (<c>seo-page-value-policy.ts</c>) afin que les balises robots, les alternates
/// hreflang, les sitemaps et les soumissions IndexNow restent alignes.
/// Un test de parite verifie que les constantes, les categories indexables, les
/// champs techniques et la table d'entites HTML ne divergent pas entre les deux
/// implementations.
/// </summary>
public static class SeoPageValuePolicy
{
    public const int MinimumImageGalleryEntries = 3;

    public const int MinimumCollectionEntries = 2;

    /// <summary>
    /// Longueur minimale, dans la langue de la page et apres normalisation
    /// (entites HTML decodees, balises retirees, espaces collapses, trim),
    /// de la description d'un element de parc indexable. Longueur en unites
    /// UTF-16, comme cote frontend.
    /// </summary>
    public const int MinimumParkItemDescriptionLength = 300;

    /// <summary>
    /// Nombre minimal de jours de prevision meteo disponibles pour qu'une
    /// page meteo de parc soit indexable. Le front applique le meme predicat
    /// au nombre de jours retournes par l'endpoint de prevision : sans
    /// prevision reelle, la page est en noindex et hors sitemap.
    /// </summary>
    public const int MinimumWeatherForecastDays = 1;

    /// <summary>
    /// Nombre minimal d'elements publics rattaches a une zone pour que sa
    /// page detail soit indexable. Une zone presque vide est une coquille de
    /// navigation, pas une page de recherche.
    /// </summary>
    public const int MinimumParkZoneItemCount = 5;

    /// <summary>
    /// Longueur minimale normalisee (meme normalisation que la description
    /// d'element) de la description d'une zone indexable, dans la langue
    /// exacte de la page. Le plancher de 300 caracteres est celui d'un
    /// paragraphe reel, deja retenu pour les fiches elements.
    /// </summary>
    public const int MinimumParkZoneDescriptionLength = 300;

    /// <summary>
    /// Nombre minimal de liens publics (attractions pour un constructeur,
    /// parcs pour un exploitant ou un fondateur) pour qu'une page de
    /// reference soit indexable.
    /// </summary>
    public const int MinimumReferenceLinkCount = 3;

    /// <summary>
    /// Longueur minimale normalisee de la description ou biographie d'une
    /// reference indexable, dans la langue exacte de la page. Meme plancher
    /// de paragraphe reel que les zones et les fiches elements.
    /// </summary>
    public const int MinimumReferenceDescriptionLength = 300;

    /// <summary>
    /// Nombre minimal de commentaires visibles pour qu'une page de
    /// discussion soit indexable. Les discussions n'ont ni sitemap ni
    /// soumission IndexNow : le predicat ne gouverne que les balises robots
    /// et hreflang du front, il est reproduit ici pour la parite.
    /// </summary>
    public const int MinimumCommentCount = 3;

    /// <summary>
    /// Longueur minimale normalisee cumulee des resumes des evenements
    /// d'une chronologie, dans la langue exacte de la page, pour qu'elle
    /// soit indexable. Arbitrage du 19 decembre 2026 : aucun seuil sur le
    /// nombre d'evenements (la mediane est de deux, un seuil a cinq aurait
    /// vide la famille) ; la qualification porte sur la substance ecrite.
    /// Le plancher de 300 caracteres cumules reprend le plancher de
    /// paragraphe reel des descriptions (fiches elements, zones,
    /// references) : une chronologie dont les evenements portent au moins
    /// un paragraphe de recit localise passe, une simple liste de dates et
    /// de titres generes automatiquement (resumes vides) reste en noindex.
    /// </summary>
    public const int MinimumHistoryTimelineSummaryLength = 300;

    /// <summary>
    /// Categories d'elements a experience nommee, seules indexables. Les
    /// restaurants, boutiques, services, transports, hotels et autres elements
    /// restent accessibles et mailles, mais en noindex et hors sitemap.
    /// </summary>
    public static readonly IReadOnlyList<ParkItemCategory> IndexableParkItemCategories = new[]
    {
        ParkItemCategory.Attraction,
        ParkItemCategory.Show,
        ParkItemCategory.Animal,
    };

    /// <summary>
    /// Definition figee des caracteristiques techniques (mesure de distribution
    /// SEO du 18 decembre 2026) : au moins un champ structure parmi fabricant,
    /// modele, materiau, assise, lancement, retenue, duree, capacite, hauteur,
    /// longueur, vitesse, chute, inversions, trains, vehicules et places.
    /// Les champs d'interieur, d'exposition a l'eau et de conditions d'acces
    /// n'en font volontairement pas partie.
    /// </summary>
    public static readonly IReadOnlyList<string> ParkItemTechnicalCharacteristicFields = new[]
    {
        "manufacturerId",
        "model",
        "materialType",
        "seatingType",
        "launchType",
        "restraintType",
        "durationInSeconds",
        "capacityPerHour",
        "heightInMeters",
        "heightInFeet",
        "lengthInMeters",
        "lengthInFeet",
        "speedInKmH",
        "speedInMph",
        "dropInMeters",
        "dropInFeet",
        "inversionCount",
        "trainCount",
        "carsPerTrain",
        "ridersPerVehicle",
    };

    private const string HtmlEntityCodePoints = "nbsp=160,iexcl=161,cent=162,pound=163,curren=164,yen=165,brvbar=166,sect=167,uml=168,copy=169,ordf=170,laquo=171,not=172,shy=173,reg=174,macr=175,deg=176,plusmn=177,sup2=178,sup3=179,acute=180,micro=181,para=182,middot=183,cedil=184,sup1=185,ordm=186,raquo=187,frac14=188,frac12=189,frac34=190,iquest=191,Agrave=192,Aacute=193,Acirc=194,Atilde=195,Auml=196,Aring=197,AElig=198,Ccedil=199,Egrave=200,Eacute=201,Ecirc=202,Euml=203,Igrave=204,Iacute=205,Icirc=206,Iuml=207,ETH=208,Ntilde=209,Ograve=210,Oacute=211,Ocirc=212,Otilde=213,Ouml=214,times=215,Oslash=216,Ugrave=217,Uacute=218,Ucirc=219,Uuml=220,Yacute=221,THORN=222,szlig=223,agrave=224,aacute=225,acirc=226,atilde=227,auml=228,aring=229,aelig=230,ccedil=231,egrave=232,eacute=233,ecirc=234,euml=235,igrave=236,iacute=237,icirc=238,iuml=239,eth=240,ntilde=241,ograve=242,oacute=243,ocirc=244,otilde=245,ouml=246,divide=247,oslash=248,ugrave=249,uacute=250,ucirc=251,uuml=252,yacute=253,thorn=254,yuml=255,quot=34,amp=38,apos=39,lt=60,gt=62,OElig=338,oelig=339,Scaron=352,scaron=353,Yuml=376,fnof=402,circ=710,tilde=732,ensp=8194,emsp=8195,thinsp=8201,zwnj=8204,zwj=8205,lrm=8206,rlm=8207,ndash=8211,mdash=8212,lsquo=8216,rsquo=8217,sbquo=8218,ldquo=8220,rdquo=8221,bdquo=8222,dagger=8224,Dagger=8225,bull=8226,hellip=8230,permil=8240,prime=8242,Prime=8243,lsaquo=8249,rsaquo=8250,oline=8254,frasl=8260,euro=8364,trade=8482,larr=8592,uarr=8593,rarr=8594,darr=8595,harr=8596,minus=8722,lowast=8727,radic=8730,infin=8734,and=8743,or=8744,cap=8745,cup=8746,int=8747,sim=8764,cong=8773,asymp=8776,ne=8800,equiv=8801,le=8804,ge=8805,sub=8834,sup=8835,nsub=8836,sube=8838,supe=8839,oplus=8853,otimes=8855,perp=8869,sdot=8901,Alpha=913,Beta=914,Gamma=915,Delta=916,Epsilon=917,Zeta=918,Eta=919,Theta=920,Iota=921,Kappa=922,Lambda=923,Mu=924,Nu=925,Xi=926,Omicron=927,Pi=928,Rho=929,Sigma=931,Tau=932,Upsilon=933,Phi=934,Chi=935,Psi=936,Omega=937,alpha=945,beta=946,gamma=947,delta=948,epsilon=949,zeta=950,eta=951,theta=952,iota=953,kappa=954,lambda=955,mu=956,nu=957,xi=958,omicron=959,pi=960,rho=961,sigmaf=962,sigma=963,tau=964,upsilon=965,phi=966,chi=967,psi=968,omega=969,thetasym=977,upsih=978,piv=982,spades=9824,clubs=9827,hearts=9829,diams=9830";

    private static readonly IReadOnlyDictionary<string, int> HtmlEntityCodePointByName = BuildHtmlEntityCodePointByName();

    private static readonly Regex HtmlEntityRegex = new Regex(
        @"&(#x[0-9a-fA-F]+|#[0-9]+|[A-Za-z][A-Za-z0-9]+);",
        RegexOptions.Compiled);

    private static readonly Regex HtmlTagRegex = new Regex(
        @"<[^>]*>",
        RegexOptions.Compiled);

    private static readonly Regex WhitespaceRegex = new Regex(
        @"[\t\n\v\f\r \u0085\u00a0\u1680\u2000-\u200a\u2028\u2029\u202f\u205f\u3000\ufeff]+",
        RegexOptions.Compiled);

    public static bool IsImageGalleryIndexable(int entryCount)
    {
        return entryCount >= MinimumImageGalleryEntries;
    }

    public static bool IsCollectionIndexable(int entryCount)
    {
        return entryCount >= MinimumCollectionEntries;
    }

    /// <summary>
    /// Les galeries d'images de parc dupliquent la fiche parente : elles ne
    /// sont jamais indexables, quel que soit le nombre d'images publiees.
    /// Les pages restent accessibles et maillees, en noindex, hors sitemap
    /// et hors soumissions IndexNow ; les images elles-memes restent
    /// decouvrables via la fiche parente.
    /// </summary>
    public static bool IsParkImageGalleryPageIndexable()
    {
        return false;
    }

    /// <summary>
    /// Meme regle que la galerie de parc, pour les galeries d'images
    /// d'elements de parc : jamais indexables, en noindex, hors sitemap et
    /// hors soumissions IndexNow.
    /// </summary>
    public static bool IsParkItemImageGalleryPageIndexable()
    {
        return false;
    }

    /// <summary>
    /// La page carte d'un parc est une page-outil sans intention de recherche
    /// autonome : jamais indexable, en noindex, hors sitemap et hors
    /// soumissions IndexNow, qu'elle affiche des reperes interactifs ou des
    /// plans officiels. La carte reste presente sur la fiche parc.
    /// </summary>
    public static bool IsParkMapPageIndexable()
    {
        return false;
    }

    /// <summary>
    /// La liste des elements d'un parc duplique la fiche parc et les zones :
    /// jamais indexable, en noindex, hors sitemap et hors soumissions
    /// IndexNow, quel que soit le nombre d'elements publics.
    /// </summary>
    public static bool IsParkItemListPageIndexable()
    {
        return false;
    }

    /// <summary>
    /// Une page meteo de parc n'est indexable que si une prevision est
    /// reellement disponible, c'est-a-dire si l'endpoint de prevision
    /// retourne au moins un jour. Meme predicat cote front.
    /// </summary>
    public static bool IsWeatherForecastIndexable(int forecastDayCount)
    {
        return forecastDayCount >= MinimumWeatherForecastDays;
    }

    /// <summary>
    /// Une page horaires n'est indexable que si le parc a des donnees
    /// d'horaires publiees. Arbitrage du 19 decembre 2026 : aucune fenetre
    /// de jours futurs, pour eviter le yo-yo saisonnier (noindex hivernal
    /// puis reindexation printaniere) ; seule l'existence de donnees compte,
    /// comme le resume de couverture utilise par le sitemap.
    /// </summary>
    public static bool IsParkOpeningHoursIndexable(bool hasScheduleData)
    {
        return hasScheduleData;
    }

    /// <summary>
    /// Une zone n'est indexable que si elle regroupe au moins cinq elements
    /// publics et porte une description reelle dans la langue de la page.
    /// Hors seuil : noindex, hors sitemap, sans hreflang, jamais 404.
    /// </summary>
    public static bool IsParkZoneIndexable(int publicItemCount, int descriptionLength)
    {
        return publicItemCount >= MinimumParkZoneItemCount
            && descriptionLength >= MinimumParkZoneDescriptionLength;
    }

    /// <summary>
    /// La liste des zones d'un parc suit la regle des collections : elle
    /// n'est indexable que si le parc compte au moins deux zones elles-memes
    /// indexables dans la langue de la page.
    /// </summary>
    public static bool IsParkZoneListIndexable(int indexableZoneCount)
    {
        return IsCollectionIndexable(indexableZoneCount);
    }

    /// <summary>
    /// Une reference (constructeur, exploitant, fondateur) n'est indexable
    /// que si elle est reliee a au moins trois entites publiques (attractions
    /// ou parcs) et porte une description reelle dans la langue de la page.
    /// </summary>
    public static bool IsReferenceIndexable(int linkCount, int descriptionLength)
    {
        return linkCount >= MinimumReferenceLinkCount
            && descriptionLength >= MinimumReferenceDescriptionLength;
    }

    /// <summary>
    /// Une page de discussion n'est indexable qu'a partir de trois
    /// commentaires visibles.
    /// </summary>
    public static bool IsCommentThreadIndexable(int commentCount)
    {
        return commentCount >= MinimumCommentCount;
    }

    /// <summary>
    /// Une chronologie n'est indexable que si elle expose au moins deux
    /// evenements (plancher de collection historique, inchange) et que les
    /// resumes de ses evenements atteignent le plancher de substance dans
    /// la langue de la page. Le nombre d'evenements seul ne qualifie plus.
    /// </summary>
    public static bool IsHistoryTimelineIndexable(int eventCount, int summaryLength)
    {
        return IsCollectionIndexable(eventCount)
            && summaryLength >= MinimumHistoryTimelineSummaryLength;
    }

    public static bool IsParkItemCategoryIndexable(ParkItemCategory category)
    {
        return IndexableParkItemCategories.Contains(category);
    }

    public static bool HasParkItemTechnicalCharacteristics(AttractionDetails? details)
    {
        if (details is null)
        {
            return false;
        }

        return !string.IsNullOrWhiteSpace(details.ManufacturerId)
            || !string.IsNullOrWhiteSpace(details.Model)
            || !string.IsNullOrWhiteSpace(details.MaterialType)
            || !string.IsNullOrWhiteSpace(details.SeatingType)
            || !string.IsNullOrWhiteSpace(details.LaunchType)
            || !string.IsNullOrWhiteSpace(details.RestraintType)
            || details.DurationInSeconds.HasValue
            || details.CapacityPerHour.HasValue
            || details.HeightInMeters.HasValue
            || details.HeightInFeet.HasValue
            || details.LengthInMeters.HasValue
            || details.LengthInFeet.HasValue
            || details.SpeedInKmH.HasValue
            || details.SpeedInMph.HasValue
            || details.DropInMeters.HasValue
            || details.DropInFeet.HasValue
            || details.InversionCount.HasValue
            || details.TrainCount.HasValue
            || details.CarsPerTrain.HasValue
            || details.RidersPerVehicle.HasValue;
    }

    /// <summary>
    /// Predicat d'indexabilite d'une fiche element dans une langue donnee.
    /// Le statut ferme definitivement et le statut admin NotRelevant excluent
    /// la fiche, comme dans le sitemap ; un element retire (Removed) reste
    /// eligible, comme dans le sitemap.
    /// </summary>
    public static bool IsParkItemIndexable(
        ParkItemCategory category,
        bool isPublishable,
        bool hasPhoto,
        bool hasTechnicalCharacteristics,
        int descriptionLength,
        string? status,
        AdminReviewStatus adminReviewStatus)
    {
        return IsParkItemCategoryIndexable(category)
            && isPublishable
            && descriptionLength >= MinimumParkItemDescriptionLength
            && (hasPhoto || hasTechnicalCharacteristics)
            && !ParkItemStatusNormalizer.IsClosedDefinitively(status)
            && adminReviewStatus != AdminReviewStatus.NotRelevant;
    }

    /// <summary>
    /// Longueurs normalisees des descriptions par langue exacte, sans fallback.
    /// Codes langue trim + minuscules ; en cas de doublon de langue, seule la
    /// premiere occurrence compte.
    /// </summary>
    public static IReadOnlyDictionary<string, int> MeasureParkItemDescriptionLengths(IEnumerable<LocalizedText>? descriptions)
    {
        return MeasureLocalizedDescriptionLengths(descriptions);
    }

    /// <summary>
    /// Meme mesure que <see cref="MeasureParkItemDescriptionLengths"/>, sous
    /// un nom neutre pour les autres entites localisees (zones, references).
    /// </summary>
    public static IReadOnlyDictionary<string, int> MeasureLocalizedDescriptionLengths(IEnumerable<LocalizedText>? descriptions)
    {
        Dictionary<string, int> lengthsByLanguage = new Dictionary<string, int>(StringComparer.Ordinal);
        if (descriptions is null)
        {
            return lengthsByLanguage;
        }

        foreach (LocalizedText description in descriptions)
        {
            string languageCode = description.LanguageCode?.Trim().ToLowerInvariant() ?? string.Empty;
            if (languageCode.Length == 0 || lengthsByLanguage.ContainsKey(languageCode))
            {
                continue;
            }

            lengthsByLanguage[languageCode] = MeasureNormalizedDescriptionLength(description.Value);
        }

        return lengthsByLanguage;
    }

    /// <summary>
    /// Longueurs normalisees cumulees des resumes d'evenements par langue
    /// exacte, sans fallback : la substance ecrite d'une chronologie dans
    /// chaque langue. Les evenements automatiques de cycle de vie, sans
    /// resume, ne contribuent pas.
    /// </summary>
    public static IReadOnlyDictionary<string, int> MeasureHistoryTimelineSummaryLengths(IEnumerable<HistoryEvent>? events)
    {
        Dictionary<string, int> lengthsByLanguage = new Dictionary<string, int>(StringComparer.Ordinal);
        if (events is null)
        {
            return lengthsByLanguage;
        }

        foreach (HistoryEvent historyEvent in events)
        {
            foreach (KeyValuePair<string, int> lengthByLanguage in MeasureLocalizedDescriptionLengths(historyEvent.Summaries))
            {
                lengthsByLanguage[lengthByLanguage.Key] = lengthsByLanguage.GetValueOrDefault(lengthByLanguage.Key) + lengthByLanguage.Value;
            }
        }

        return lengthsByLanguage;
    }

    /// <summary>
    /// Longueur UTF-16 apres decodage des entites HTML, suppression des
    /// balises, collapse des espaces et trim. Normalisation strictement
    /// identique a celle du frontend.
    /// </summary>
    public static int MeasureNormalizedDescriptionLength(string? value)
    {
        if (string.IsNullOrEmpty(value))
        {
            return 0;
        }

        string decoded = HtmlEntityRegex.Replace(value, static match => DecodeHtmlEntity(match));
        string withoutTags = HtmlTagRegex.Replace(decoded, string.Empty);
        string collapsed = WhitespaceRegex.Replace(withoutTags, " ");
        return collapsed.Trim(' ').Length;
    }

    private static string DecodeHtmlEntity(Match match)
    {
        string body = match.Groups[1].Value;
        int codePoint;
        if (body.StartsWith("#x", StringComparison.Ordinal))
        {
            if (!int.TryParse(body.AsSpan(2), NumberStyles.HexNumber, CultureInfo.InvariantCulture, out codePoint))
            {
                return match.Value;
            }
        }
        else if (body.StartsWith("#", StringComparison.Ordinal))
        {
            if (!int.TryParse(body.AsSpan(1), NumberStyles.None, CultureInfo.InvariantCulture, out codePoint))
            {
                return match.Value;
            }
        }
        else if (!HtmlEntityCodePointByName.TryGetValue(body, out codePoint))
        {
            return match.Value;
        }

        if (codePoint < 1 || codePoint > 0x10FFFF || (codePoint >= 0xD800 && codePoint <= 0xDFFF))
        {
            return match.Value;
        }

        return char.ConvertFromUtf32(codePoint);
    }

    private static IReadOnlyDictionary<string, int> BuildHtmlEntityCodePointByName()
    {
        Dictionary<string, int> codePointByName = new Dictionary<string, int>(StringComparer.Ordinal);
        foreach (string pair in HtmlEntityCodePoints.Split(','))
        {
            string[] parts = pair.Split('=');
            codePointByName[parts[0]] = int.Parse(parts[1], CultureInfo.InvariantCulture);
        }

        return codePointByName;
    }
}
