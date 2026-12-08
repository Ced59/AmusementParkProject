using System;

namespace Apf.Mobile.PackContracts;

/// <summary>Entry of an independently authenticated trust snapshot, not an envelope claim.</summary>
public sealed record PackTrustedKey(string Id, byte[] SubjectPublicKeyInfo, DateTimeOffset NotBeforeUtc,
    DateTimeOffset NotAfterUtc);
