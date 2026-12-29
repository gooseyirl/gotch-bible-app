# Fonts

The app bundles two fonts from Google Fonts, both under the SIL Open Font
License 1.1 (`OFL.txt`):

- `res/font/bricolage_extrabold.ttf`: Bricolage Grotesque, a static instance
  of the variable font at wght 800, opsz 48, wdth 100, subset to Latin-1.
- `res/font/atkinson_regular.ttf`, `atkinson_bold.ttf`: Atkinson Hyperlegible,
  subset to Latin-1.

Made with fontTools:
`python3 -m fontTools.varLib.instancer "BricolageGrotesque[opsz,wdth,wght].ttf" wght=800 opsz=48 wdth=100`
then `pyftsubset <font> --unicodes="U+0020-007E,U+00A0-00FF,U+2018-201F,U+2026,U+2013,U+2014,U+2022,U+00B7"`.
