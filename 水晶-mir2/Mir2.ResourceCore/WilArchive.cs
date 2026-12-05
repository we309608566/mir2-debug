using System;
using System.IO;
using System.Text;

namespace Mir2.ResourceCore;

/// <summary>
/// Read-only reader for the classic WIL/WIX image-library pair used by the original Mir2 client.
/// Pixel bytes remain indexed; rendering and GPU texture creation belong to the platform layer.
/// </summary>
public sealed class WilArchive : IDisposable
{
    private readonly FileStream _wil;
    private readonly BinaryReader _reader;
    private readonly int[] _offsets;
    private readonly bool _legacyImageRecords;
    private readonly byte[] _palette;

    public int ImageCount => _offsets.Length;
    public int HeaderSize { get; }
    public bool IsLegacyHeader { get; }
    public string Title { get; }
    public byte[] Palette => (byte[])_palette.Clone();

    private WilArchive(FileStream stream, BinaryReader reader, int[] offsets,
        byte[] palette, int headerSize, bool legacy, string title)
    {
        _wil = stream;
        _reader = reader;
        _offsets = offsets;
        _palette = palette;
        HeaderSize = headerSize;
        IsLegacyHeader = legacy;
        _legacyImageRecords = legacy;
        Title = title;
    }

    public static WilArchive Open(string wilPath)
    {
        if (string.IsNullOrWhiteSpace(wilPath))
            throw new ArgumentException("A WIL path is required.", nameof(wilPath));

        string wixPath = Path.ChangeExtension(wilPath, ".WIX");
        if (!File.Exists(wilPath)) throw new FileNotFoundException("WIL file not found.", wilPath);
        if (!File.Exists(wixPath)) throw new FileNotFoundException("Matching WIX index file not found.", wixPath);

        var stream = new FileStream(wilPath, FileMode.Open, FileAccess.Read, FileShare.ReadWrite);
        var reader = new BinaryReader(stream);
        try
        {
            byte[] wix = File.ReadAllBytes(wixPath);
            Candidate? candidate = TryCandidate(stream, wix, legacy: true);
            Candidate? modern = TryCandidate(stream, wix, legacy: false);

            // The official client treats VerFlag == 0 as the old header marker. If both
            // layouts validate (possible with unusual palette bytes), do not silently guess.
            if (candidate != null && modern != null)
                throw new InvalidDataException("WIL/WIX header layout is ambiguous; refusing to guess.");
            Candidate chosen = modern ?? candidate
                ?? throw new InvalidDataException("WIL/WIX headers or index offsets are invalid.");

            stream.Position = chosen.PaletteOffset;
            byte[] palette = ReadExactly(reader, 256 * 4);
            return new WilArchive(stream, reader, chosen.Offsets, palette,
                chosen.WilHeaderSize, chosen.Legacy, chosen.Title);
        }
        catch
        {
            reader.Dispose();
            stream.Dispose();
            throw;
        }
    }

    public WilImage? ReadImage(int index)
    {
        if (index < 0 || index >= _offsets.Length)
            throw new ArgumentOutOfRangeException(nameof(index));

        int offset = _offsets[index];
        if (offset <= 0) return null;

        lock (_wil)
        {
            _wil.Position = offset;
            short width = _reader.ReadInt16();
            short height = _reader.ReadInt16();
            short x = _reader.ReadInt16();
            short y = _reader.ReadInt16();

            if (width <= 0 || height <= 0 || width > 8192 || height > 8192)
                throw new InvalidDataException($"Invalid WIL image dimensions at index {index}: {width}x{height}.");

            // The Delphi record contains a 32-bit pointer after the four SmallInt fields
            // in the modern 32-bit client. The legacy record omits those four bytes.
            if (!_legacyImageRecords) _reader.ReadInt32();

            int stride = checked(((width + 3) / 4) * 4);
            int byteCount = checked(stride * height);
            long remaining = _wil.Length - _wil.Position;
            if (byteCount > remaining)
                throw new InvalidDataException($"WIL image {index} is truncated: need {byteCount} bytes, have {remaining}.");

            byte[] pixels = ReadExactly(_reader, byteCount);
            return new WilImage(index, width, height, x, y, stride, pixels);
        }
    }

    public byte[] ConvertToRgba32(WilImage image, bool flipVertical = true, byte transparentIndex = 0)
    {
        if (image == null) throw new ArgumentNullException(nameof(image));
        byte[] rgba = new byte[checked(image.Width * image.Height * 4)];
        for (int y = 0; y < image.Height; y++)
        {
            int sourceY = flipVertical ? image.Height - 1 - y : y;
            for (int x = 0; x < image.Width; x++)
            {
                byte paletteIndex = image.Pixels[sourceY * image.RowStride + x];
                int p = (y * image.Width + x) * 4;
                int c = paletteIndex * 4;
                // WIL stores Windows RGBQUAD entries (B, G, R, reserved).
                rgba[p] = _palette[c + 2];
                rgba[p + 1] = _palette[c + 1];
                rgba[p + 2] = _palette[c];
                rgba[p + 3] = paletteIndex == transparentIndex ? (byte)0 : (byte)255;
            }
        }
        return rgba;
    }

    private static Candidate? TryCandidate(FileStream wil, byte[] wix, bool legacy)
    {
        int wilHeaderSize = legacy ? 56 : 60;
        int wixHeaderSize = legacy ? 48 : 52;
        if (wil.Length < wilHeaderSize + 1024 || wix.Length < wixHeaderSize) return null;

        byte[] header = new byte[wilHeaderSize];
        lock (wil)
        {
            wil.Position = 0;
            int read = wil.Read(header, 0, header.Length);
            if (read != header.Length) return null;
        }

        int imageCount = ReadInt32(header, 44);
        int colorCount = ReadInt32(header, 48);
        int paletteSize = ReadInt32(header, 52);
        int versionFlag = legacy ? 0 : ReadInt32(header, 56);

        // The official Delphi reader treats VerFlag == 0 as the old layout.
        // In the old layout byte 56 is already palette data, so it must not be
        // inspected as a marker: palette entry zero is arbitrary source data.
        if (!legacy && versionFlag == 0) return null;

        if (imageCount < 0 || imageCount > 1_000_000) return null;
        if (colorCount < 0 || colorCount > 256) return null;
        if (paletteSize < 0 || paletteSize > 4096) return null;
        if ((long)wilHeaderSize + 1024 > wil.Length) return null;

        int indexCount = ReadInt32(wix, 44);
        if (indexCount < imageCount || indexCount > 1_000_000) return null;
        if ((long)wixHeaderSize + (long)indexCount * 4 > wix.Length) return null;

        int[] offsets = new int[imageCount];
        for (int i = 0; i < imageCount; i++)
        {
            int value = ReadInt32(wix, wixHeaderSize + i * 4);
            if (value < 0 || value >= wil.Length) return null;
            offsets[i] = value;
        }

        // Validate non-empty records against the selected record-header size and image bounds.
        for (int i = 0; i < offsets.Length; i++)
        {
            int offset = offsets[i];
            if (offset == 0) continue;
            if ((long)offset + (legacy ? 8 : 12) > wil.Length) return null;
            byte[] info = ReadAt(wil, offset, legacy ? 8 : 12);
            int width = ReadInt16(info, 0);
            int height = ReadInt16(info, 2);
            if (width == 0 && height == 0) continue;
            if (width <= 0 || height <= 0 || width > 8192 || height > 8192) return null;
            long payload = (long)((width + 3) / 4 * 4) * height;
            if ((long)offset + (legacy ? 8 : 12) + payload > wil.Length) return null;
        }

        string title = DecodePascalTitle(header);
        return new Candidate(offsets, wilHeaderSize, wilHeaderSize, legacy, title);
    }

    private static string DecodePascalTitle(byte[] header)
    {
        int length = Math.Min((int)header[0], 40);
        return Encoding.ASCII.GetString(header, 1, length).TrimEnd('\0', ' ');
    }

    private static byte[] ReadAt(FileStream stream, long offset, int count)
    {
        lock (stream)
        {
            long old = stream.Position;
            try
            {
                stream.Position = offset;
                byte[] result = new byte[count];
                int total = 0;
                while (total < count)
                {
                    int read = stream.Read(result, total, count - total);
                    if (read == 0) throw new EndOfStreamException();
                    total += read;
                }
                return result;
            }
            finally { stream.Position = old; }
        }
    }

    private static byte[] ReadExactly(BinaryReader reader, int count)
    {
        byte[] result = reader.ReadBytes(count);
        if (result.Length != count) throw new EndOfStreamException("Unexpected end of WIL data.");
        return result;
    }

    private static int ReadInt32(byte[] data, int offset) =>
        data[offset] | data[offset + 1] << 8 | data[offset + 2] << 16 | data[offset + 3] << 24;

    private static short ReadInt16(byte[] data, int offset) =>
        unchecked((short)(data[offset] | data[offset + 1] << 8));

    public void Dispose()
    {
        _reader.Dispose();
        _wil.Dispose();
    }

    private sealed class Candidate
    {
        public int[] Offsets { get; }
        public int WilHeaderSize { get; }
        public int PaletteOffset { get; }
        public bool Legacy { get; }
        public string Title { get; }

        public Candidate(int[] offsets, int wilHeaderSize, int paletteOffset, bool legacy, string title)
        {
            Offsets = offsets;
            WilHeaderSize = wilHeaderSize;
            PaletteOffset = paletteOffset;
            Legacy = legacy;
            Title = title;
        }
    }
}

public sealed class WilImage
{
    public int Index { get; }
    public int Width { get; }
    public int Height { get; }
    public int OffsetX { get; }
    public int OffsetY { get; }
    public int RowStride { get; }
    public byte[] Pixels { get; }

    internal WilImage(int index, int width, int height, int x, int y, int stride, byte[] pixels)
    {
        Index = index;
        Width = width;
        Height = height;
        OffsetX = x;
        OffsetY = y;
        RowStride = stride;
        Pixels = pixels;
    }
}
