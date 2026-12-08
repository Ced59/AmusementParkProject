using System;
using System.Collections.Generic;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Security.Cryptography;
using System.Text.Json;
using Apf.Mobile.PackContracts;

if (args.Length != 1) throw new ArgumentException("Expected trusted fixture directory");
var root = args[0];
var payload = File.ReadAllBytes(Path.Combine(root, "fixtures", "manifest-v1.synthetic.json"));
using var vector = JsonDocument.Parse(File.ReadAllBytes(Path.Combine(root, "fixtures", "signature-v1.synthetic.json")));
using var schema = JsonDocument.Parse(File.ReadAllBytes(Path.Combine(root, "manifest-v1.schema.json")));
var v = vector.RootElement;
string Field(string name) => v.GetProperty(name).GetString()!;
var keyId = Field("keyId");
var signature = Field("signatureBase64Url");
if (Convert.ToHexString(SHA256.HashData(payload)).ToLowerInvariant() != Field("payloadSha256"))
    throw new Exception("Fixture digest mismatch");
var spki = PackContractReader.DecodeBase64Url(Field("publicKeySpkiBase64Url"), 200);
var entry = new PackTrustedKey(keyId, spki, new DateTimeOffset(2026, 12, 1, 0, 0, 0, TimeSpan.Zero),
    new DateTimeOffset(2027, 1, 1, 0, 0, 0, TimeSpan.Zero));
var trust = new PackTrustSnapshot(new[] { entry }, Array.Empty<string>(), entry.NotAfterUtc);
var context = new PackValidationContext("fixture-park", "fr", "essential", "android", "0.2.0",
    new DateTimeOffset(2026, 12, 8, 0, 0, 0, TimeSpan.Zero), true,
    new HashSet<string>(StringComparer.Ordinal) { "catalog" }, 0, new HashSet<string>(StringComparer.Ordinal));
byte[] Envelope(byte[] data, string key, string algorithm, string sig) => JsonSerializer.SerializeToUtf8Bytes(
    new PackEnvelopeV1 { KeyId = key, Algorithm = algorithm,
        PayloadBase64Url = PackContractReader.EncodeBase64Url(data), SignatureBase64Url = sig });
var manifest = PackContractReader.Read(Envelope(payload, keyId, "ES256-P1363", signature), trust, schema.RootElement, context);
if (manifest.ParkId != "fixture-park" || manifest.TotalTransferBytes != 79) throw new Exception("Unexpected fixture");
void Reject(byte[] bytes, string name)
{
    try { PackContractReader.Read(bytes, trust, schema.RootElement, context); }
    catch (FormatException) { Console.WriteLine("Rejected " + name); return; }
    throw new Exception("Accepted invalid case: " + name);
}
var altered = (byte[])payload.Clone();
altered[0] ^= 1;
Reject(Envelope(altered, keyId, "ES256-P1363", signature), "tampered payload");
Reject(Envelope(payload, "unknown-key", "ES256-P1363", signature), "unknown key");
Reject(Envelope(payload, keyId, "none", signature), "algorithm downgrade");
var sig = PackContractReader.DecodeBase64Url(signature, 86);
sig[0] ^= 1;
Reject(Envelope(payload, keyId, "ES256-P1363", PackContractReader.EncodeBase64Url(sig)), "tampered signature");
Reject(Envelope(payload, keyId, "ES256-P1363", signature + "="), "noncanonical base64");
Reject(new byte[PackContractReader.MaxEnvelopeBytes + 1], "oversized envelope");
Reject(System.Text.Encoding.UTF8.GetBytes("{\"keyId\":\"x\",\"\\u006beyId\":\"y\"}"), "duplicate member");
void RejectSemantic(PackManifestV1 m, PackValidationContext policy, string name)
{
    try { PackManifestValidator.ValidateNewRevision(m, policy); }
    catch (FormatException) { Console.WriteLine("Rejected " + name); return; }
    throw new Exception("Accepted invalid semantic case: " + name);
}
RejectSemantic(manifest, context with { ParkId = "other-park" }, "wrong park");
RejectSemantic(manifest, context with { ClockTrusted = false }, "untrusted clock");
RejectSemantic(manifest, context with { LastAcceptedSequence = 1 }, "rollback");
RejectSemantic(manifest, context with { RevokedRevisionIds = new HashSet<string> { manifest.RevisionId } }, "revoked revision");
RejectSemantic(manifest, context with { AppVersion = "0.1.5" }, "incompatible app");
RejectSemantic(manifest, context with { NowUtc = new DateTimeOffset(2027, 1, 2, 0, 0, 0, TimeSpan.Zero) }, "expired");
RejectSemantic(manifest with { RequiredFreeBytes = 1 }, context, "free space");
RejectSemantic(manifest with { TotalTransferBytes = 1 }, context, "size mismatch");
RejectSemantic(manifest with { FallbackLocales = new[] { "fr" } }, context, "fallback cycle");
RejectSemantic(manifest with { Chunks = new[] { manifest.Chunks[0] with { RightId = "missing" } } }, context, "missing right");
RejectSemantic(manifest with { Chunks = new[] { manifest.Chunks[0], manifest.Chunks[0] with { Id = "other" } } }, context, "duplicate path");
RejectSemantic(manifest with { Rights = new[] { manifest.Rights[0] with { ExpiresAtUtc = "2026-12-03T00:00:00Z" } } }, context, "expired rights");
RejectSemantic(manifest with { Readiness = manifest.Readiness with { Map = true } }, context, "unbacked readiness");
RejectSemantic(manifest with { ValidityByDataType = manifest.ValidityByDataType with { Catalog = "2026-12-02T00:00:00Z" } }, context, "stale catalog");
void RejectTrust(PackTrustSnapshot snapshot, string name)
{
    try { PackContractReader.Read(Envelope(payload, keyId, "ES256-P1363", signature), snapshot, schema.RootElement, context); }
    catch (FormatException) { Console.WriteLine("Rejected " + name); return; }
    throw new Exception("Accepted invalid trust: " + name);
}
RejectTrust(new PackTrustSnapshot(new[] { entry }, new[] { keyId }, entry.NotAfterUtc), "revoked key");
RejectTrust(new PackTrustSnapshot(new[] { entry }, Array.Empty<string>(), context.NowUtc), "expired trust");
RejectTrust(new PackTrustSnapshot(new[] { entry with { NotAfterUtc = context.NowUtc } }, Array.Empty<string>(), entry.NotAfterUtc), "expired key");
RejectTrust(new PackTrustSnapshot(new[] { entry with { NotBeforeUtc = context.NowUtc.AddDays(1) } }, Array.Empty<string>(), entry.NotAfterUtc), "future key");
using var replacement = ECDsa.Create(ECCurve.NamedCurves.nistP256);
var next = new PackTrustedKey("fixture-next", replacement.ExportSubjectPublicKeyInfo(), entry.NotBeforeUtc, entry.NotAfterUtc);
var overlap = new PackTrustSnapshot(new[] { entry, next }, Array.Empty<string>(), entry.NotAfterUtc);
var nextSignature = PackContractReader.EncodeBase64Url(replacement.SignData(payload, HashAlgorithmName.SHA256,
    DSASignatureFormat.IeeeP1363FixedFieldConcatenation));
_ = PackContractReader.Read(Envelope(payload, keyId, "ES256-P1363", signature), overlap, schema.RootElement, context);
_ = PackContractReader.Read(Envelope(payload, next.Id, "ES256-P1363", nextSignature), overlap, schema.RootElement, context);
RejectTrust(new PackTrustSnapshot(new[] { next }, Array.Empty<string>(), next.NotAfterUtc), "retired key");
var chunk = manifest.Chunks[0];
var chunkBytes = Convert.FromBase64String(File.ReadAllText(Path.Combine(root, "fixtures", "catalog.json.gz.base64")));
using (var stream = new MemoryStream(chunkBytes, writable: false))
{
    PackChunkIntegrity.VerifyTransfer(stream, chunk);
    stream.Position = 0;
    PackChunkIntegrity.VerifyGzipExpansion(stream, chunk);
    stream.Position = 0;
    using var gzip = new GZipStream(stream, CompressionMode.Decompress);
    using var catalog = JsonDocument.Parse(gzip);
    using var catalogSchema = JsonDocument.Parse(File.ReadAllBytes(Path.Combine(root, "catalog-record-v1.schema.json")));
    PackPublicCatalogGate.Validate(catalog.RootElement, catalogSchema.RootElement, manifest.ParkId, "fr", "fr", true, true);
    void RejectCatalog(string? locale, bool visible, bool right, JsonElement record)
    {
        try { PackPublicCatalogGate.Validate(record, catalogSchema.RootElement, manifest.ParkId, "fr", locale, visible, right); }
        catch (FormatException) { return; }
        throw new Exception("Accepted forbidden catalog");
    }
    RejectCatalog(null, true, true, catalog.RootElement);
    RejectCatalog("en", true, true, catalog.RootElement);
    RejectCatalog("fr", false, true, catalog.RootElement);
    RejectCatalog("fr", true, false, catalog.RootElement);
    using var privateRecord = JsonDocument.Parse("{\"parkId\":\"fixture-park\",\"isVisible\":true,\"name\":\"Test\",\"journal\":\"private\"}");
    RejectCatalog("fr", true, true, privateRecord.RootElement);
}
void RejectChunk(Action verify, string name)
{
    try { verify(); }
    catch (FormatException) { Console.WriteLine("Rejected " + name); return; }
    throw new Exception("Accepted invalid chunk: " + name);
}
var corrupted = (byte[])chunkBytes.Clone();
corrupted[0] ^= 1;
RejectChunk(() => PackChunkIntegrity.VerifyTransfer(new MemoryStream(corrupted), chunk), "corrupted chunk");
RejectChunk(() => PackChunkIntegrity.VerifyTransfer(new MemoryStream(chunkBytes[..^1]), chunk), "truncated chunk");
RejectChunk(() => PackChunkIntegrity.VerifyTransfer(new MemoryStream(chunkBytes), chunk with { TransferBytes = 1 }), "oversized chunk");
RejectChunk(() => PackChunkIntegrity.VerifyGzipExpansion(new MemoryStream(chunkBytes), chunk with { ExpandedBytes = 1 }), "expansion bomb bound");
var sortedInput = manifest with
{
    Sources = new[] { manifest.Sources[0] with { Id = "extra-source" }, manifest.Sources[0] },
    Rights = new[] { manifest.Rights[0] with { Id = "extra-right" }, manifest.Rights[0] }
};
var reordered = sortedInput with { Sources = sortedInput.Sources.Reverse().ToArray(), Rights = sortedInput.Rights.Reverse().ToArray() };
var deterministic = PackManifestWriter.Write(sortedInput, schema.RootElement, context);
if (!deterministic.SequenceEqual(PackManifestWriter.Write(reordered, schema.RootElement, context)))
    throw new Exception("Nondeterministic manifest bytes");
var generatedSignature = PackContractReader.EncodeBase64Url(replacement.SignData(deterministic, HashAlgorithmName.SHA256,
    DSASignatureFormat.IeeeP1363FixedFieldConcatenation));
_ = PackContractReader.Read(Envelope(deterministic, next.Id, "ES256-P1363", generatedSignature), overlap, schema.RootElement, context);
Console.WriteLine("APF_PACK_DOTNET synthetic signature, schema, semantic, trust, chunk and deterministic payload checks passed");
