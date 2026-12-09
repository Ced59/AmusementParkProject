using System;
using System.Collections.Generic;
using System.Linq;

namespace Apf.Mobile.PackContracts;

/// <summary>Time-limited key selection from an independently trusted snapshot.
/// Authenticating, persisting and monotonically replacing that snapshot is a separate integration gate.
/// No keys are obtained from pack envelopes.
/// </summary>
public sealed class PackTrustSnapshot
{
    private readonly Dictionary<string, PackTrustedKey> _keys = new(StringComparer.Ordinal);
    private readonly HashSet<string> _revoked;
    private readonly DateTimeOffset _validUntil;

    public PackTrustSnapshot(IEnumerable<PackTrustedKey> keys, IEnumerable<string> revoked, DateTimeOffset validUntil)
    {
        foreach (var key in keys.Take(33))
        {
            PackContractReader.Require(_keys.Count < 32 && !string.IsNullOrWhiteSpace(key.Id) &&
                key.NotBeforeUtc < key.NotAfterUtc && key.SubjectPublicKeyInfo.Length == 91 &&
                !_keys.ContainsKey(key.Id), "trust_snapshot");
            _keys.Add(key.Id, key with { SubjectPublicKeyInfo = (byte[])key.SubjectPublicKeyInfo.Clone() });
        }
        var revokedIds = revoked.Take(129).ToArray();
        PackContractReader.Require(revokedIds.Length <= 128, "trust_snapshot");
        _revoked = revokedIds.ToHashSet(StringComparer.Ordinal);
        _validUntil = validUntil;
    }

    internal DateTimeOffset ValidUntilFor(string id, PackValidationContext context)
    {
        _ = Resolve(id, context);
        DateTimeOffset keyExpiry = _keys[id].NotAfterUtc;
        return keyExpiry < _validUntil ? keyExpiry : _validUntil;
    }

    internal byte[] Resolve(string id, PackValidationContext context)
    {
        PackContractReader.Require(context.ClockTrusted && context.NowUtc < _validUntil && !_revoked.Contains(id), "trust");
        if (!_keys.TryGetValue(id, out var key)) throw PackContractReader.Invalid("key");
        PackContractReader.Require(key.NotBeforeUtc <= context.NowUtc && context.NowUtc < key.NotAfterUtc, "key_time");
        return (byte[])key.SubjectPublicKeyInfo.Clone();
    }
}
