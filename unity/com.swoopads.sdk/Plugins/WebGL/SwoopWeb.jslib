// WebGL: banners on a WebGL page use the Swoop web tag in the page around the canvas (https://docs.swoopads.xyz/tag/), never
// over the game. This only opens the offers screen in a new tab after the player's tap.
mergeInto(LibraryManager.library, {
  SwoopWebOpenOffers: function (url) {
    var u = UTF8ToString(url);
    if (/^https:\/\//.test(u)) window.open(u, '_blank', 'noopener');
  },
});
