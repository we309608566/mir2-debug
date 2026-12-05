using System;
using System.IO;
using Mir2.ResourceCore;

static class Program
{
    static int Main()
    {
        try
        {
            VerifyLegacyPair();
            VerifyModernPair();
            VerifyMissingIndexFails();
            Console.WriteLine("WIL/WIX resource-core smoke tests passed.");
            return 0;
        }
        catch (Exception ex)
        {
            Console.Error.WriteLine(ex);
            return 1;
        }
    }

    private static void VerifyLegacyPair() => VerifyPair(legacy: true);
    private static void VerifyModernPair() => VerifyPair(legacy: false);

    private static void VerifyPair(bool legacy)
    {
        string root = Path.Combine(Path.GetTempPath(), "mir2-wil-test-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(root);
        string wil = Path.Combine(root, "ChrSel.WIL");
        string wix = Path.Combine(root, "ChrSel.WIX");
        try
        {
            const int width = 2, height = 2;
            int header = legacy ? 56 : 60;
            int record = legacy ? 8 : 12;
            int paletteStart = header;
            int recordOffset = header + 1024;
            byte[] wilBytes = new byte[recordOffset + record + 8];
            wilBytes[0] = 6;
            Array.Copy(System.Text.Encoding.ASCII.GetBytes("WEMADE"), 0, wilBytes, 1, 6);
            WriteInt32(wilBytes, 44, 1);
            WriteInt32(wilBytes, 48, 256);
            WriteInt32(wilBytes, 52, 1024);
            if (!legacy) WriteInt32(wilBytes, 56, 0x12345678);

            // Give legacy palette entry zero non-zero bytes: legacy detection
            // must not mistake palette data for a modern VerFlag field.
            wilBytes[paletteStart] = legacy ? (byte)0x31 : (byte)0;
            // Palette entry 0 is transparent black; entry 1 is opaque red.
            wilBytes[paletteStart + 4] = 0;
            wilBytes[paletteStart + 5] = 0;
            wilBytes[paletteStart + 6] = 255;
            WriteInt16(wilBytes, recordOffset, width);
            WriteInt16(wilBytes, recordOffset + 2, height);
            WriteInt16(wilBytes, recordOffset + 4, -3);
            WriteInt16(wilBytes, recordOffset + 6, 7);
            int pixels = recordOffset + record;
            wilBytes[pixels + 0] = 1;
            wilBytes[pixels + 1] = 0;
            wilBytes[pixels + 2] = 0;
            wilBytes[pixels + 3] = 1;

            byte[] wixBytes = new byte[(legacy ? 48 : 52) + 4];
            wixBytes[0] = 6;
            Array.Copy(System.Text.Encoding.ASCII.GetBytes("WEMADE"), 0, wixBytes, 1, 6);
            WriteInt32(wixBytes, 44, 1);
            if (!legacy) WriteInt32(wixBytes, 48, 0x23456789);
            WriteInt32(wixBytes, legacy ? 48 : 52, recordOffset);

            File.WriteAllBytes(wil, wilBytes);
            File.WriteAllBytes(wix, wixBytes);

            using var archive = WilArchive.Open(wil);
            Assert(archive.ImageCount == 1, "image count");
            Assert(archive.IsLegacyHeader == legacy, "header version");
            Assert(archive.Title == "WEMADE", "title");
            WilImage image = archive.ReadImage(0) ?? throw new Exception("missing image");
            Assert(image.Width == width && image.Height == height, "dimensions");
            Assert(image.OffsetX == -3 && image.OffsetY == 7, "offset");
            Assert(image.RowStride == 4 && image.Pixels.Length == 8, "aligned pixel stride");
            byte[] rgba = archive.ConvertToRgba32(image, flipVertical: false);
            Assert(rgba[0] == 255 && rgba[1] == 0 && rgba[2] == 0 && rgba[3] == 255, "palette conversion");
            Assert(rgba[7] == 0, "transparent palette index");
        }
        finally
        {
            Directory.Delete(root, recursive: true);
        }
    }

    private static void VerifyMissingIndexFails()
    {
        string root = Path.Combine(Path.GetTempPath(), "mir2-wil-missing-" + Guid.NewGuid().ToString("N"));
        Directory.CreateDirectory(root);
        string wil = Path.Combine(root, "Missing.WIL");
        try
        {
            File.WriteAllBytes(wil, new byte[64]);
            bool failed = false;
            try { using var _ = WilArchive.Open(wil); }
            catch (FileNotFoundException) { failed = true; }
            Assert(failed, "missing WIX must fail");
        }
        finally { Directory.Delete(root, recursive: true); }
    }

    private static void WriteInt32(byte[] data, int offset, int value)
    {
        data[offset] = (byte)value; data[offset + 1] = (byte)(value >> 8);
        data[offset + 2] = (byte)(value >> 16); data[offset + 3] = (byte)(value >> 24);
    }

    private static void WriteInt16(byte[] data, int offset, int value)
    {
        data[offset] = (byte)value; data[offset + 1] = (byte)(value >> 8);
    }

    private static void Assert(bool condition, string name)
    {
        if (!condition) throw new Exception("Assertion failed: " + name);
    }
}
