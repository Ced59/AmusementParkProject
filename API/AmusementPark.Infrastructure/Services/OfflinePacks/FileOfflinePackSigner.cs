using System.Security.Cryptography;
using System.Text.RegularExpressions;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using Apf.Mobile.PackContracts;

namespace AmusementPark.Infrastructure.Services.OfflinePacks;

/// <summary>ECDSA P-256 signer using a separately mounted PKCS#8 DER private key.
/// No fallback/generated production keys, no key export or logging, no persistent key cache.</summary>
public sealed class FileOfflinePackSigner(string keyId, string privateKeyPath) : IOfflinePackSigner
{
    public async Task<PackEnvelopeV1> SignAsync(ReadOnlyMemory<byte> payload, CancellationToken cancellationToken)
    {
        if (!Regex.IsMatch(keyId, @"\A[A-Za-z0-9][A-Za-z0-9_-]{0,95}\z")
            || payload.Length is <= 0 or > PackContractReader.MaxPayloadBytes)
        {
            throw new FormatException("pack_signer_input");
        }
        byte[] keyBytes = await OfflinePackProtectedFiles.ReadAsync(privateKeyPath, 4096, cancellationToken);
        try
        {
            using ECDsa key = ECDsa.Create();
            key.ImportPkcs8PrivateKey(keyBytes, out int consumed);
            if (consumed != keyBytes.Length || key.KeySize != 256
                || key.ExportParameters(false).Curve.Oid.Value != "1.2.840.10045.3.1.7")
            {
                throw new CryptographicException("pack_signer_profile");
            }
            cancellationToken.ThrowIfCancellationRequested();
            byte[] data = payload.ToArray();
            byte[] signature = key.SignData(data, HashAlgorithmName.SHA256,
                DSASignatureFormat.IeeeP1363FixedFieldConcatenation);
            return new PackEnvelopeV1
            {
                KeyId = keyId, Algorithm = "ES256-P1363",
                PayloadBase64Url = PackContractReader.EncodeBase64Url(data),
                SignatureBase64Url = PackContractReader.EncodeBase64Url(signature)
            };
        }
        finally { CryptographicOperations.ZeroMemory(keyBytes); }
    }
}
