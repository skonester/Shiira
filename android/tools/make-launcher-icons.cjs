// Regenerates Shiira for Android's launcher, notification and TV banner icons
// from the desktop logo (assets/shiira.png). Run from the repository root,
// which has jimp installed: node android/tools/make-launcher-icons.cjs
const path = require('path');
const { Jimp } = require('jimp');

const root = path.resolve(__dirname, '..', '..');
const res = path.join(root, 'android', 'app', 'src', 'main', 'res');
const logoPath = path.join(root, 'assets', 'shiira.png');

// Matches ic_launcher_background.xml and the TV banner.
const BACKGROUND = 0x15131cff;
const DENSITIES = { mdpi: 1, hdpi: 1.5, xhdpi: 2, xxhdpi: 3, xxxhdpi: 4 };

async function logoAt(size) {
  const logo = await Jimp.read(logoPath);
  return logo.resize({ w: size, h: size });
}

function canvas(w, h, color = 0x00000000) {
  return new Jimp({ width: w, height: h, color });
}

// A white silhouette of the logo (alpha kept), for monochrome and status-bar icons.
function silhouette(image) {
  image.scan(0, 0, image.width, image.height, (x, y, idx) => {
    const a = image.bitmap.data[idx + 3];
    image.bitmap.data[idx] = 255;
    image.bitmap.data[idx + 1] = 255;
    image.bitmap.data[idx + 2] = 255;
    image.bitmap.data[idx + 3] = a > 24 ? 255 : 0;
  });
  return image;
}

function circleMask(image) {
  const r = image.width / 2;
  image.scan(0, 0, image.width, image.height, (x, y, idx) => {
    const dx = x + 0.5 - r;
    const dy = y + 0.5 - r;
    if (dx * dx + dy * dy > r * r) image.bitmap.data[idx + 3] = 0;
  });
  return image;
}

async function main() {
  for (const [density, scale] of Object.entries(DENSITIES)) {
    const dir = path.join(res, `mipmap-${density}`);

    // Adaptive foreground/monochrome: 108dp canvas, logo inside the 66dp safe zone.
    const adaptive = Math.round(108 * scale);
    const inner = Math.round(66 * scale);
    const offset = Math.round((adaptive - inner) / 2);
    const fg = canvas(adaptive, adaptive).composite(await logoAt(inner), offset, offset);
    await fg.write(path.join(dir, 'ic_launcher_foreground.png'));
    const mono = canvas(adaptive, adaptive).composite(silhouette(await logoAt(inner)), offset, offset);
    await mono.write(path.join(dir, 'ic_launcher_monochrome.png'));

    // Legacy icons (pre-Android 8 launchers): 48dp, logo on the dark background.
    const legacy = Math.round(48 * scale);
    const legacyLogo = Math.round(legacy * 0.78);
    const pad = Math.round((legacy - legacyLogo) / 2);
    const square = canvas(legacy, legacy, BACKGROUND).composite(await logoAt(legacyLogo), pad, pad);
    await square.write(path.join(dir, 'ic_launcher.png'));
    const round = circleMask(canvas(legacy, legacy, BACKGROUND).composite(await logoAt(legacyLogo), pad, pad));
    await round.write(path.join(dir, 'ic_launcher_round.png'));

    // Status-bar notification icon: 24dp white silhouette.
    const notification = Math.round(24 * scale);
    await silhouette(await logoAt(notification)).write(path.join(res, `drawable-${density}`, 'ic_notification_logo.png'));
  }

  // Android TV banner: 320x180, logo left of centre on the dark background.
  const banner = canvas(320, 180, BACKGROUND).composite(await logoAt(140), 90, 20);
  await banner.write(path.join(res, 'drawable-nodpi', 'tv_banner.png'));
  console.log('icons written');
}

main().catch(err => {
  console.error(err);
  process.exit(1);
});
