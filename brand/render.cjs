// Optional. Run with Node and sharp available to regenerate the committed platform assets.
const sharp = require('sharp');
const {join} = require('node:path');
async function render() {
  for (const [file,width] of [['webos/icon',80],['webos/largeIcon',130],['tizen/icon',512],
      ['app/res/drawable-nodpi/icon',192],['app/res/drawable-nodpi/banner',640]]) {
    const source = file.endsWith('banner') ? 'banner.svg' : 'icon.svg';
    await sharp(join(__dirname,source),{density:288}).resize(width).png().toFile(join(__dirname,'..',file+'.png'));
  }
}
render().catch(error=>{console.error(error); process.exitCode=1;});
