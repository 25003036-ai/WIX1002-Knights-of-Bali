using System;
using System.IO;
using KnightsOfBaliUI;
using Xunit;

namespace KnightsOfBaliUI.Tests
{
    public class GeoPointTests
    {
        [Fact]
        public void BaliPointIsValid()
        {
            Assert.True(new GeoPoint(-8.7180, 115.1686).IsValid);
        }

        [Fact]
        public void ZeroIsUnknown()
        {
            Assert.False(GeoPoint.Unknown.IsValid);
        }

        [Theory]
        [InlineData(91.0, 115.0)]
        [InlineData(-8.7, 181.0)]
        [InlineData(double.NaN, 115.0)]
        public void OutOfRangeIsInvalid(double lat, double lng)
        {
            Assert.False(new GeoPoint(lat, lng).IsValid);
        }

        [Fact]
        public void KutaToUbudIsAboutTwentyFiveKm()
        {
            double km = new GeoPoint(-8.7180, 115.1686)
                .DistanceKmTo(new GeoPoint(-8.5069, 115.2625));
            Assert.InRange(km, 20.0, 32.0);
        }
    }

    public class SpotLineTests
    {
        [Fact]
        public void LegacyBinRowHasNoCoordinates()
        {
            SpotMarker[] spots = SpotLine.ParseAll("BIN|S001|Kuta|Near gate|Plastic|NONE");
            Assert.Single(spots);
            Assert.Equal("BIN", spots[0].Kind);
            Assert.False(spots[0].HasRealCoordinates);
        }

        [Fact]
        public void NewDirtyRowCarriesCoordinatesAndPhoto()
        {
            SpotMarker[] spots = SpotLine.ParseAll(
                "DIRTY|S002|Seminyak|Litter|U001|CLEANED|S002_1.jpg|-8.690500|115.157400");
            Assert.Single(spots);
            Assert.True(spots[0].IsCleaned);
            Assert.True(spots[0].HasRealCoordinates);
            Assert.Equal(-8.6905, spots[0].Location.Latitude, 4);
            Assert.Equal("S002_1.jpg", spots[0].Photo);
        }

        [Fact]
        public void EmptyAndErrorsProduceNoMarkers()
        {
            Assert.Empty(SpotLine.ParseAll("EMPTY"));
            Assert.Empty(SpotLine.ParseAll("ERROR|NotFound|No spots"));
        }
    }

    public class EventLineTests
    {
        [Fact]
        public void SeatsSurviveTheExtraCoordinateFields()
        {
            EventModel[] legacy = EventLine.ParseAll(
                "E001|Kuta Cleanup|Beach|2026-12-10|20|2|U003,U004");
            EventModel[] current = EventLine.ParseAll(
                "E001|Kuta Cleanup|Beach|2026-12-10|20|2|U003,U004|-8.718000|115.168600");

            Assert.Equal(2, legacy[0].Joined);
            Assert.Equal(20, legacy[0].MaxCapacity);
            Assert.False(legacy[0].HasLocation);

            Assert.Equal(2, current[0].Joined);
            Assert.Equal(20, current[0].MaxCapacity);
            Assert.True(current[0].HasLocation);
        }
    }

    public class BaliAreasTests
    {
        [Fact]
        public void LookupIgnoresCaseAndPadding()
        {
            GeoPoint point;
            Assert.True(BaliAreas.TryLookup("  Kuta  ", out point));
            Assert.Equal(-8.7180, point.Latitude, 4);
        }

        [Fact]
        public void UnknownNameHasNoExactPoint()
        {
            GeoPoint point;
            Assert.False(BaliAreas.TryLookup("near the temple", out point));
        }

        [Fact]
        public void NearestAreaForKutaCoordinate()
        {
            Assert.Equal("Kuta", BaliAreas.NearestAreaName(new GeoPoint(-8.7190, 115.1690)));
        }

        [Fact]
        public void ApproximatePointIsAlwaysUsable()
        {
            Assert.True(BaliAreas.ApproximatePointFor("near the temple").IsValid);
        }
    }

    public class SessionStoreTests : IDisposable
    {
        private readonly string originalPath = SessionStore.FilePath;
        private readonly string tempFile;

        public SessionStoreTests()
        {
            tempFile = Path.Combine(Path.GetTempPath(), "kob-session-" + Guid.NewGuid() + ".txt");
            SessionStore.FilePath = tempFile;
        }

        // A realistic 32-hex token, as PasswordUtil.newToken() issues.
        private const string Token =
            "0123456789abcdef0123456789abcdef";

        [Fact]
        public void SaveThenLoadRoundTripsTokenAndProfile()
        {
            SessionStore.Save(Token, "U007", "LOCAL", "Made", 120, 2, "Bali Scout");
            SessionStore.Remembered remembered = SessionStore.Load();
            Assert.NotNull(remembered);
            Assert.Equal(Token, remembered.Token);
            Assert.Equal("U007", remembered.UserId);
            Assert.Equal("LOCAL", remembered.Role);
            Assert.Equal("Made", remembered.Name);
            Assert.Equal(120, remembered.Points);
            Assert.Equal(2, remembered.Level);
            Assert.Equal("Bali Scout", remembered.Badge);
        }

        [Fact]
        public void ClearRemovesTheRememberedSession()
        {
            SessionStore.Save(Token, "U001", "GOV", "Gov", 0, 1, "");
            SessionStore.Clear();
            Assert.Null(SessionStore.Load());
        }

        [Fact]
        public void MissingFileLoadsNothing()
        {
            Assert.Null(SessionStore.Load());
        }

        [Fact]
        public void LegacyBareUserIdFileIsRejected()
        {
            // The pre-auth format stored a bare user ID; it cannot log in
            // any more, so Load treats it as "nothing remembered".
            File.WriteAllText(tempFile, "U001");
            Assert.Null(SessionStore.Load());
        }

        [Fact]
        public void NonHexOrShortTokenIsRejected()
        {
            File.WriteAllText(tempFile, "zznot-a-token|U001|LOCAL|X");
            Assert.Null(SessionStore.Load());
            File.WriteAllText(tempFile, "abc|U001|LOCAL|X");
            Assert.Null(SessionStore.Load());
        }

        public void Dispose()
        {
            SessionStore.FilePath = originalPath;
            try
            {
                if (File.Exists(tempFile)) { File.Delete(tempFile); }
            }
            catch (Exception)
            {
            }
        }
    }

    public class LoginReplyTests
    {
        // The auth-hardened login reply is 8 fields; the token is last.
        private const string Reply =
            "OK|LOCAL|U001|Kadek|45|2|Bali Scout|0123456789abcdef0123456789abcdef";

        [Fact]
        public void LoginReplyHasEightFieldsAndTokenLast()
        {
            ApiResult result = new ApiResult(Reply);
            Assert.True(result.IsOk);
            Assert.Equal(8, result.Fields.Length);
            Assert.Equal("LOCAL", result.Field(1));
            Assert.Equal("U001", result.Field(2));
            Assert.Equal("Kadek", result.Field(3));
            Assert.Equal("45", result.Field(4));
            Assert.Equal("2", result.Field(5));
            Assert.Equal("Bali Scout", result.Field(6));
            Assert.Equal("0123456789abcdef0123456789abcdef", result.Field(7));
        }

        [Fact]
        public void LoginFailureIsAPlainError()
        {
            ApiResult result = new ApiResult(
                "ERROR|InvalidInput|Invalid user ID or password");
            Assert.False(result.IsOk);
            Assert.Equal("InvalidInput", result.ErrorName);
            Assert.Equal("Invalid user ID or password", result.ErrorMessage);
        }

        [Fact]
        public void SessionExpiredLineMatchesApiClientConstant()
        {
            ApiResult result = new ApiResult(ApiClient.SessionExpiredMessage);
            Assert.True(result.IsError);
            Assert.Equal("UnauthorizedAccessException", result.ErrorName);
            Assert.Equal("Session expired or not logged in - please login again",
                result.ErrorMessage);
        }
    }

    public class PhotoNamerTests
    {
        [Fact]
        public void UnsafeCharactersBecomeUnderscores()
        {
            Assert.Equal("a_b", PhotoNamer.Sanitise("a|b"));
        }

        [Fact]
        public void SeparatorsAreRemovedFromNames()
        {
            string cleaned = PhotoNamer.Sanitise("../../etc/passwd");
            Assert.DoesNotContain("/", cleaned);
            Assert.DoesNotContain("\\", cleaned);
        }

        [Fact]
        public void TempFileKeepsTheJpgtExtension()
        {
            Assert.EndsWith(".jpg", PhotoNamer.TempFileFor("S002"));
        }
    }
}
