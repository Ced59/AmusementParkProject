using System;
using System.Collections.Generic;
using System.Linq;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.Json.Serialization;
using System.Text.RegularExpressions;

namespace Apf.Mobile.PackContracts;

/// <summary>Isolated contract reader. No network, persistence, installation or production key.</summary>
public static class PackContractReader
{
    public const int MaxEnvelopeBytes = 256 * 1024;
    public const int MaxPayloadBytes = 180000;
    private static readonly UTF8Encoding StrictUtf8 = new(false, true);
    private static readonly JsonSerializerOptions Wire = new()
    {
        UnmappedMemberHandling = JsonUnmappedMemberHandling.Disallow,
        RespectNullableAnnotations = true,
        RespectRequiredConstructorParameters = true,
        MaxDepth = 32
    };
    private static readonly Regex Id = new(@"\A[A-Za-z0-9][A-Za-z0-9_-]{0,95}\z", RegexOptions.CultureInvariant);
    // DER SubjectPublicKeyInfo for named P-256, uncompressed point. No other curve/profile.
    private static readonly byte[] P256Prefix = Convert.FromHexString("3059301306072A8648CE3D020106082A8648CE3D03010703420004");

    public static PackManifestV1 Read(
        ReadOnlySpan<byte> envelopeBytes,
        IReadOnlyDictionary<string, byte[]> trustedKeys,
        JsonElement manifestSchema,
        PackValidationContext context)
    {
        using var outer = Parse(envelopeBytes, MaxEnvelopeBytes);
        var obj = outer.RootElement;
        Require(obj.ValueKind == JsonValueKind.Object && obj.EnumerateObject().Count() == 4, "envelope");
        Require(obj.TryGetProperty("keyId", out _) && obj.TryGetProperty("algorithm", out _) &&
                obj.TryGetProperty("payloadBase64Url", out _) && obj.TryGetProperty("signatureBase64Url", out _), "envelope");
        var envelope = obj.Deserialize<PackEnvelopeV1>(Wire) ?? throw Invalid("envelope");
        Require(Id.IsMatch(envelope.KeyId) && envelope.Algorithm == "ES256-P1363", "profile");
        Require(trustedKeys.TryGetValue(envelope.KeyId, out var spki), "key");
        Require(spki is not null && spki.Length == 91 && spki.AsSpan().StartsWith(P256Prefix), "key_profile");
        var payload = DecodeBase64Url(envelope.PayloadBase64Url, 240000);
        var signature = DecodeBase64Url(envelope.SignatureBase64Url, 86);
        Require(payload.Length <= MaxPayloadBytes && signature.Length == 64, "signature_size");
        using var key = ECDsa.Create();
        key.ImportSubjectPublicKeyInfo(spki!, out var consumed);
        Require(consumed == spki!.Length && key.KeySize == 256, "key_profile");
        Require(key.VerifyData(payload, signature, HashAlgorithmName.SHA256,
            DSASignatureFormat.IeeeP1363FixedFieldConcatenation), "signature");
        // Only authenticated bytes enter the business parser.
        using var document = Parse(payload, MaxPayloadBytes);
        PackSchemaValidator.Validate(document.RootElement, manifestSchema);
        var manifest = document.RootElement.Deserialize<PackManifestV1>(Wire) ?? throw Invalid("manifest");
        PackManifestValidator.ValidateNewRevision(manifest, context);
        return manifest;
    }

    private static JsonDocument Parse(ReadOnlySpan<byte> bytes, int limit)
    {
        Require(bytes.Length > 0 && bytes.Length <= limit, "size");
        var document = JsonDocument.Parse(StrictUtf8.GetString(bytes), new JsonDocumentOptions { MaxDepth = 32 });
        try
        {
            CheckDuplicates(document.RootElement);
            return document;
        }
        catch
        {
            document.Dispose();
            throw;
        }
    }

    private static void CheckDuplicates(JsonElement element)
    {
        if (element.ValueKind == JsonValueKind.Object)
        {
            var names = new HashSet<string>(StringComparer.Ordinal);
            foreach (var property in element.EnumerateObject())
            {
                Require(names.Add(property.Name), "duplicate_member");
                CheckDuplicates(property.Value);
            }
        }
        else if (element.ValueKind == JsonValueKind.Array)
            foreach (var item in element.EnumerateArray()) CheckDuplicates(item);
    }

    public static string EncodeBase64Url(ReadOnlySpan<byte> bytes) =>
        Convert.ToBase64String(bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_');

    public static byte[] DecodeBase64Url(string value, int maxLength)
    {
        Require(value.Length > 0 && value.Length <= maxLength &&
            value.All(c => char.IsAsciiLetterOrDigit(c) || c is '-' or '_') && value.Length % 4 != 1, "base64url");
        var padded = value.Replace('-', '+').Replace('_', '/') + new string('=', (4 - value.Length % 4) % 4);
        var decoded = Convert.FromBase64String(padded);
        Require(EncodeBase64Url(decoded) == value, "base64url_canonical");
        return decoded;
    }

    internal static void Require(bool condition, string code)
    {
        if (!condition) throw Invalid(code);
    }

    internal static FormatException Invalid(string code) => new(code);
}
