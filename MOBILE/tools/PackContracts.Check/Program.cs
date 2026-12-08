using System;
using System.Collections.Generic;
using System.IO;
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
var keys = new Dictionary<string, byte[]>(StringComparer.Ordinal)
{
    [keyId] = PackContractReader.DecodeBase64Url(Field("publicKeySpkiBase64Url"), 200)
};
byte[] Envelope(byte[] data, string key, string algorithm, string sig) => JsonSerializer.SerializeToUtf8Bytes(
    new PackEnvelopeV1 { KeyId = key, Algorithm = algorithm,
        PayloadBase64Url = PackContractReader.EncodeBase64Url(data), SignatureBase64Url = sig });
var manifest = PackContractReader.Read(Envelope(payload, keyId, "ES256-P1363", signature), keys, schema.RootElement);
if (manifest.ParkId != "fixture-park" || manifest.TotalTransferBytes != 79) throw new Exception("Unexpected fixture");
void Reject(byte[] bytes, string name)
{
    try { PackContractReader.Read(bytes, keys, schema.RootElement); }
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
Console.WriteLine("APF_PACK_DOTNET synthetic signature and strict schema checks passed");
