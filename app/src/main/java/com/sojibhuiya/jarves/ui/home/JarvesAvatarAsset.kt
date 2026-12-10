package com.sojibhuiya.jarves.ui.home

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64

/**
 * 0.2.60: the home-page avatar, the subdued cyan hologram portrait approved in chat
 * (media-generation-voice-jarves-memory-skills-ch-0-af92efcc-...webp).
 *
 * The GitHub write path only carries UTF-8 text, so the picture cannot be
 * pushed as a binary drawable — it rides here as base64 and is decoded
 * once, on first use. If the bytes ever fail to decode, [loadAvatarBitmap]
 * returns null and the home screen falls back to the voice orb, so a bad
 * asset can never blank the home page.
 */
object JarvesAvatarAsset {

    private val base64Webp: String =
        "UklGRnAdAABXRUJQVlA4IGQdAAAwZgGdASrkAsECPqFOoEw5v7SoJVl5m/AUCWlu/BSw9MoPpq3Vd55VZ807odsr/M5YV5kObdRf" +
        "zff9fiBuCf/8wuAf/+sf0C/hn9/1H4F/5/Tv8J/7PIP8H/1csl97mOvkUToHdVVkKqqqqr0dVVVVV6BmZmZmZmZmZmZmZmZmclhQ" +
        "KLjWxJMo1rKe2kZo+m1NVHsQVRcmaWHziU+wiJFZVp63mQpNuEETL6w5JopTwvjXb2n6OOV8tOe7yNA//etcfERS7202bAc+Wp9k" +
        "z+4WujHrFXrSg7gnkzOJGInk19jaLrJr6CDyayyqqlp8H3QAQn0S/yKFKYXCQZ7hLPunAQ1Xg0WAMXYRp4BArCPQ+EJpBbseVVDw" +
        "sp7NmZwuWMzMzMzMzySoC/c0Aryvev5ZmVllLkwmStSNoA2nG9iR2bYWm0CaTD9PWvmTY+MjZmirjz14XLGZnmg7u7nOw0zuPemd" +
        "ovNxjFpsjd9lXNISme6gQguNrFAt+GA/W9+62fUkdY0VpMFZyq8Ub59Ug8vzM0/qqqqheXDNz5FpcRExMyBK36V44cTEizBKtldJ" +
        "jU/a14zsHe6H67tcbr+u+ew7gD0lHQEtrclfQH0bJa2B7TmpYhnBwkr+x02mTNs1RqnEg1au6vCBWcb77KoyzTJqwyPBZ0ULuryZ" +
        "owLw2znXNQjEPfC1xamHSmwv8rs1/0bkRERCCpZK0+z73d5tHkImsTxtx0wA9xSsY2ZEyGdrHs9THf4wdwA5MAfISy27hKxj7dNZ" +
        "QHhT8QDu7vH5n5i81XLExTcO/cFTkCtvT3dm2taE+3NSooi0Zryy07aBfH5nNat85eDBhZPQiaydu8e8zAsJFqOwOhuPZK1teisT" +
        "NbEUi4Mb6t6+ncjEMwEkfmY16sfaGLUsQs7hrXsXVkl1RKv+Amn1s02XmElK5lXz58pR1zc+9UJw9sHCl5LX0F9TWHkgwcDi9aSe" +
        "e7nSRd9sidbqj/1rqg1qjbQshF3UCxzoze+M6THpnyjTI16TomvAzWzL8W9+eHYE7UveqGaphYos6u0xRIDeqMFwl3SHPThV52j2" +
        "DYDfojbiSxGc6qoL+hbRLDEqA0mzFimAhCYV5mwRoIQm6IwwvvgO/vTxQaauRX5Wf/uOTHkGEAGizoS2LAjbXk0zIiADIeQoAvL+" +
        "5QcpUNiLuUupz9EuVB8d7w0xAzPi7iArV/reBJMmgqMfqN3Dc5PJHJdJBL9iRcM0lRYfk1x7nrrIF/ldY+l+Z0vpigeJaMOPrecf" +
        "j+B1mu7wHscMNklkLBYWqNm+x3aCbaXTw6c7US1moNO/DvU2ciMTYzx1GXBC502A+xkcFSHqiwStmTfI83qiJs1WcOEQJekUXQW1" +
        "CQHSyoC0ZGYiB2wCl6uSoFSyRsEy03C9YqyQDNUwMmTmslRzm7A1JClsSoia4PnLVnPbO0g2llYdgRhVEbxe3aiHsQDS5ARB97/r" +
        "GRpXiA+I7VwX0PBZVKCcmAC5IMcYR3jw6/VCOkly0lkhlrx1RtoXkoWIytx0NIm2u5Fb9bAsjo12MPVMF2mprNEIZhJ/8Pf4lO+l" +
        "WAdeq9sfDoWVQbQ/x+fHvdLEciUGHl4vXVXhF54fGMv0kB44LJvIA1BVaoElY0LdgFJmoYHZfb52vIz/4Qd4yPiJhve1mokTi1iX" +
        "teQt/HFVPCOomub5MdE26wbpP37U/iXJQsU1zp8sxlvENhnOcpTkJ4mqTly5dUVT9qM6A9c6KUaT6gOAsW9oXVXwthDcJ9dct2cF" +
        "UBD8ALaDkloWLPgMe1giiGH+lGbB/rWa0s9ATxrtT24pDYPg2OcFCoLgkcVUs/uEe5azyS/59R6QeJ3Q+fTFQHe0ZER3JAZt+ji0" +
        "YXjxrt3lOT1fOEU9oRB2z0JyMtw0gQMBDn1DSkGh8slmwU5ytgk/wlfS1wia/r0OJt+OYHOi8l9VUT6ZBvcPODD9vGauD04hINse" +
        "Pt2Yq4jz6DYkPFn3E061o3Zg+6Ca4TFZ7HoJpin8PhQN3cUb/9/teHw9eYkU6LVVSrtHTkpBf1uh9DLWL35S8bB6mzJssW1VKOPd" +
        "3VRgP9CsFmAbi0rnLPXblF3MG+5PZg1NCqEit4ezIqlCwQ0H3DvW56RHpPNF/2ygLiy6vyrOO5+F4kj6CWumRmX1+2t/nYKI/d3P" +
        "eT/Z6OdCzlMentfYaj2jF4UDpODYRtMr3U2+ZC0jmi46NH9mYYNRgzNJWHJyGO2zD3vcLecjS3aPmYLDfDph9M497j7CBRB28kKn" +
        "+rJcuKH1Sk5xYBs72xokB4suOAUa6nFhMVZHPyi+9PjeU1ml+poWG2PAbe2ixnWCLvX+vZLSv1vHBPa4JsHXYB/VGCFPDuorHOk/" +
        "4g5BHYikQ4TST5T1n0X5hWOkg04QkzjCMe8bIRyBDHqkBkFWjXeSjnMlJabgpmKqH0C9qOXmyh32wuF6WXYwVqRpJLZsBx3+wVqC" +
        "kxT4ysl8b4Sp4fi2D6lRxvLYVvZgrscX7bbBuM3sHnBBBFnes/u0FmDtWUDGBWa0IjefmJxGCg2cupqcxIXZ7QbdvVMAfRAbeWD4" +
        "TJCNFUQi6YJOKlCBPLYrBIM4G2Dqbd2VWZhcBLe009wHukzJOsdpYSBI052npKtLsZDtUU6XjzLd21duB99a2mJ1WAwY6zGmx4FD" +
        "y2cnqPBhv7Kxj6+4VaQmxnotB59hSQH12WneRCN7dI/w6vmzYL6pAVbL7KT5cM8nWfwZnvXYs1hgc1XObwVywxJ8jWpLTgmQpJmI" +
        "1hR76C7XKlkE4ImhRA9ZB/kr6Uu5rRSfLHqCwmYqREEMva9Kx56i2S2mVD2FaMQyziZ0SpeCB6W18mHwVoi97c3k/JzoibaBkVUI" +
        "xqwV2rTdfHZE3mcks3UnjfrdpbjMmrgOfsSjjEX/C0RwAKvXCuA6p23vvIQn0QC5625obBrJBpfinh45qgTMyPORrdUy4h3+FEZw" +
        "u9pCA19+ETHBcUPe9h4lJkQB2VJ6sJ6fBg4TScwq0LnoZaOOGHDciiHNkaFAqdQtjOFUBIs8fElS4E4YgX/ROUfNv7pjboZe/WQL" +
        "ArDy8QXp5vLatfbfbR8IJJeTfm7v9877v7YYV6CPrKXajC14YlCina7mQuOL2tbDvS+qORkIIE8m76sNB78jE5eekANssO5TLzTI" +
        "GnQlNWChItGaSzM6+nhlDOzTDhu2A7BYdEbOcTcNuCzO6BOGL5i4MUv9yhhHGZh2j5pDCV540J84Dv1NKQ6izWzQwOq+0BFQcOxs" +
        "iGg5ehWyD2do8mjBDfbGg5Bm7PC077MQTjG+/7NdwO5nKLjLZ2F9HMBSCAz6wY5da1u9+DIDGRbvVwqhMe4Wu7qwFtCseNPzMfzI" +
        "log432/0GM+GL+7r4HSrJhPnC4LfyM4+BDbQVp0CfLaMjZ0ofInTg7qYzFl/sYDD0ku7h0QJ8i1Hm8hGXLTXxH4yeJ5EZRJ7OxdZ" +
        "6aZKTfsCc+G+nkzlV/gGZ0HGtrrh++b9dBF/2yBXUlt+8rgF1kbChjO2eb2i/1ohAio5FjqpDL93W/F8DtF6Ku85g3LlPYGuKCcP" +
        "PW/e4hVb5EFrc8j1fEZ9O2KP14ErcxERIDCvJEFkbkIQ3Mh1ZQoN/U9lHAZK/S3C51mopyypChkJQMZui78qgf4jiJP1XNNosO33" +
        "IzGWJMwGqaDqsTpNiIut4rNa0bJvdmussIUVeSOFekf9qXWZp5e0x1dkU2uZRbIu9LL2EXVmZrTmbVQv1mZMdZmtP8H+AzQeqqpC" +
        "eMrmRs4eCoWZl/3/jMzMzMzMzNcPiImnd3d3fsrqquk/VVuMGZmkZmZmNAAA/vTvKLhmcj8WDDqBb9nmofurJu+dwKYtYdMm+0AX" +
        "IODOQUt6dYPPS1cyLn51gD5Jd8jX+BNjIwj8mRWLtisJ4Bdm2AaBWl896X60VkAbpTuAEjKgANboiG8PP5WK/NJ6/4fDxTDulnsk" +
        "h3VC+GdKdrwba5zraCEEUuSNwjiERyKE2g8VPNwgNWEcD9IcSALo0X3tUQAHfLqmfr0zq4LPFNyEP18P1Iuz6r6uL1Rau5Y5GKlU" +
        "O+vmM5FYQvIfjR9c3JOYR/S6AEaEfRONnJybfml7DrBL5C/FGNIydkFTJRShr0hhuD9sekOsYAFc14txa3ZYOshzLPIYfNkvN+m/" +
        "tjYGGm+f+KliibnKzLTgXiXlH3bhcn6W0g+lP4xzxv87VM0NZO07mKNbJuHDyqJDdMXVjLlowZbTtUvhSyCfRZ0J7fqcJJ9O0kmB" +
        "aPaZes8FGRewABYibEQeWI0Ry9cqiBNngigRTIFgRO9Ca9uLaVMdlj+3DYvxIKkeGfyxGX6vNc8r2Sju0EETN/35oKTit5bzLvR+" +
        "3qvbPXoylgbkhpwWi9d9iOK9fk6UaocY1cDt+j6Mb20Mlhx8AHZuWJIN3bMYA2xwQn5gi7WGMQDxK9ZuvW+ucYedR+Yx07AalHPl" +
        "xtxazfY9NRw7vCcOMLllp6hfXaIb/3qWF1t25CLxjkDlVmHOgqtXwb1FEmSsrpY3lqdODN/136nVviGa86phqwURrB2gxpl4MHy8" +
        "CB8ls4hLspXWtyjgw11ePcU1a+1rE1PCTVLRFl4QQkbrVccs7Vg94vdIusZAw3k69g/tsjGP7TDeX270e0obsUyOIFLL5jxoMfai" +
        "m53GSwl1NoRU/NnCtbNgi2m6QAYDSIrMtLJj60pcOdaVdAPWIwlZKbpLvAJ0XBIg+LAPHqMxZMEFlWFw11lnPDAsFXcWCyIJAVyp" +
        "BVDfphnsmmDiWjDlkD0wgZ9El15hb2PczjoQf/VIW4f993uCm0mawRxOdkW8RaBOBrwz23phaFVCwt4Kalv7+kH8EG7HXcmbowEW" +
        "qkdhXZ8hhF0NzcDprFnqRPuwvTy04Fk8Vj1RlNbv5MTgAbnhCUaev3L9ZBa+w1c7HB6DuEKCvg218cG2xUaAenbAExYla63uTU2g" +
        "T0pM1dvSHrhqXSZnYly2/gm7xZq5bjxShMMF1RtqiU6LX+SUJwPj5ABVHf2lczyqhQl48Y1RzmGwuDDiGWmTPXSwD+sy+/01ydp8" +
        "dWzQXMnpBtxoJ28cVJjT5Cgwnt7omKwdb5NC1b57ygNGT4Wjj8umzKjQYmNuAmEpvuKOXIOTyyAwKMCoE3/vA+drz6S+MkoD22vE" +
        "S3Rd4xULA+MK10veeIJvBb2pTpJw73w5Ep/iNxZdwTjZdDWD3K7PiegU2VapzDpzW0y/UPXOmWTX716z6C2CPEN0ag/jYOOFin1G" +
        "6cd/YyQZGe+SAseZYxA5o45/j2+xfAXmDiaKnVSqjsSGnhTQIX7cNbAaXLbXckl5FudsFcQ1am1QVvcnt+lJxZ77AsWNYnf4z2uw" +
        "pndGCKXnKhJevW+dRpLb29U7l4ixQCFygyo7XiW82nErleB/s1NFuEM+uSwS+NiLo5CNO37mIKzEJdHqCkjI5IT03+EX3KOU3/7/" +
        "iFkZShPfIiIF2NSccE7YxmH+wDyaJbgljWcfrOa0q5m0uXEektEkr4sXyFx2y+EsEmTjTsP55J96CoFFYNE0eCTfbuSAkIeAIz0x" +
        "GLVUNk8Sq4j5T7G1YX45oQ9sPFVGdKAYQTL1oLRJ7SHFfbS4jp1HzjT6HU6RlBffs3amylMoULbatWzIEPpmRF8OwiFcoRIJu+Ie" +
        "KFMJ9xvPhtwvekCa65Cpg1jcpg9S3RtxPxzRICkgMNg5OMVxh9699Le9AbqmZK+Vjdns/RSqJfuguTzXfSpTFNBYbSiqANZrLsr/" +
        "6eNF9kPdj+BQ3z2sY7YLu9sa9VQ2LxyXvlgjBdmoAsii1LP/azyAKXB+4yAIsGYqIt+De5uvoy97yvd/dijbd3owwONa0cWGFV8S" +
        "ehrUbuked/ngaRtbuK3mdsFurSV15vZ4KohXYcKHmAF2Vp0XqL4K+F+OU7n1f2oAUuBex27OVkxl4ZMq/Pn0i8AsaUnOmP5dQo90" +
        "akj0l6EuA4BePoY7Ehi2FrZFM+okujMeR2iKSvr96wX2pns+bqvyX4YrLsTSka7NJo20SzslHYUdnfZ7vg4qn01IH9aDd1Uf/y1K" +
        "ALeNcWSV0CaZAAcb2fvk0IwR2F04Ev15umkvtka8bIluPEfJPr1vE37aZIZAXH4LAUHrGPsZLdPPfj/voLORo238v1uT+vOhJyPx" +
        "ckg1gDOfk3nAkHU7BNh7ai1Uooff7jt07VNtOmav3ArJU/AXBi+9GP/koM/DFkK7No4GC6A+1X/Uk7fES7xM+MlaS0kZrX37HRig" +
        "TJQDJU/IP4ZgOI81aQ1pWneVVPpixHR1BbVjz4zt7n4o42YA+Y0CoUMKI0kk1hhy5DY/utHC/vFexYHjN2kaF4kVUWQvmW+wh2QW" +
        "uebgTDQ5wy1Oq21aA8qxEnd8Nl6DJbwMRX3+vV1ar/3GnPqscOX6OELyIt/ZgCa5gY02LLV5LRuUEqAjDYHL2NMF2TUUJPQAmuI+" +
        "OlNfTnseVwQqoTUZ6VRwKJo7Mii5jGknvyVVsFpGcfVmy1uPcoFPZce0ivh9Fs1l6Ef1CWALPU1SSXMtqdTYMHfqt3MGwu4qOjXM" +
        "TgCpLftF406KUEk8dMk9IY21v2Tc0EBGRJLsaJYC3GrHI1lsXhHO4uAcrToWPiU8+V5bupUFY6Z1kUIRVsbE94loZm1iAGXfCkIc" +
        "pN4JWRudb9zEX7wbSmSWfsSkD2iN5o9DeryxnZ7UH8Tv5rPR4bINIuefPB1C3NCL6DNsJ47RPBej8HzX7pE/cKQ/rmc3ubXVUE0E" +
        "n10A0YwrVAmlOsT8MXCaoLx8nhh4WzgkV5TbQF4RnklZ5QWfMrrKjD0m1M5m+9zv0LBMLy346MfVQsauClhtgUPOqVLB17hf+d5n" +
        "iUl4hNZauOTMfdNZMP/A26D7K7fSXLwT3hegkHZluymlZoUge+KHm42BsvktsDNypTDY++B8QXIpGAzIM0sP3ZpjziNk4TwFJJsb" +
        "lVdCvLA3a59iA4TKimPqM8Q0TlleZB9/0022ey/HEI6/cwhwB8et5QE0l8FvofPvLpXYoZ7Z3PiMHMRyXmjcr4HcUGLwj9jvbdlX" +
        "YQNzDmanZQIqmJOqMQRlXuMg7adWfH6fknvQr3XwwGufd2fLefOrt4TutjCVqD5STwavUTC8AIe22cPCmpIKVWFH5GgM8VA4wNjr" +
        "gPjSiz/7Hrsbnlyv6M6ZbaOgeyW/x/KdaPFOClzSd6xRiscd5im7/4PAXhguhJadubHZkngD26ZlOC+LnfZkf4eUS5mjjwnd6e5S" +
        "HKjbCwyI+2hoZpkcjgPdWO27R6Ck5/VSLdEZBXkJTbfn+Mf9VH9TxYx1H6t4asPbxnHBGIuawBrSCnH0bwmWri1jGE5xmFhQLEQx" +
        "jfWw5lK8oELFxdzC39N/O2giQJ0RVQUHvPj+MXxZnzNvt8pFJTk9gi33f6TmceJ9SpPTHnAsy2OqWlJh3XlMNTjAENaRipTXGRmH" +
        "35xeOtbz6HWP8q41Vx5RA6x0FEo93QpOF9Op1ErUWckQIWeQAjr4v8w0WMn9mA7mVv91auRhjMLja76q63rEAawH4sNvUqK0anXf" +
        "eafBsW8hVDHqukMPmARmDk92Cg5GrLru85csOuTQGJX6KqZmYVGTdR4bcLjRgo1mwUtwUcjwl2iXJG19cycYIM4S8j47ag90VjYV" +
        "HMh/LOIjMR5V/I7tCnyDDQp0jpmsqZm00nO6+f5rA+3vGe7Oh0xkwfrvovWJ8a0/l5N/a6xlaqav8LRrJkvBohAWRaQJgCu6sdng" +
        "Tpe1KYfgJM6lvUzETLOrvYU7RYS1UW2AbfyX2QJF5zQABUdNfm0cf/9sE0Mp4IXm7msiBWLEjQ8/2XRumx/x6YFSgSlq6+UTSs+O" +
        "okLgOVCH1AoQ6P5k98aWvNJluRhm7RNAV7o35ZxUatNiSiJW7RzZzrIOkBjLCJF2Uibs1jwNwQDm3SUQI5RLT1dkfJbs3P4xq3pk" +
        "Xfa+AoKkSHWUSIus+XwyRENxZrFpOc91eev9+K1TKMpV666G4VkAMfDDfhV7j2z7Uu/1CpAKjr/VFlZflFv9d8JUFr4T8usE1ZX/" +
        "Fs/kPNL9WS9CnabuM2qv1adu2uvlcoHp0xee/If6DifKZyszwbYiBO+gvwJ7pVtUHb8J4LclARpJ1OzAi3gq5art4tUMhzvPx/xO" +
        "iXAyWVpxA6/po/M8x63G2Jb1aGSVskiY7OCJjoH5LUPlIUAytQsIDRBp939EOPFVMX8Glna/cMlBybqAnDUdbxLZhcoGTqiUdwSd" +
        "+yLAFUVG1Re4dIIsbKgIdS+/TIXVv4/Annrwv6JVrGj8NJm/aqGc7D691Sy60YxlpUmViGfOl2mYzoXBTpcQrPsQ+Eajrg5PWHKv" +
        "dOaWUEmxSMzKTGv3nS9L7TGAB/fRRm7BJ0HwNnYIvdrBV8vPr2P0LXBRn6EoNaqtVd78GnYx5YaG+UHZ6gWJsxzuRJsfRc64gEbW" +
        "HzbISX8J6gVgbipO7LP1x0QPYniDHmGAtjaN5o9lTl5UK4qlEe6nbnARV4A9iQ69Qt3mo6xi1NfYVsqhqsKz9ecj9pQpv2Dl5lNC" +
        "I6YCMtrAQfIh+Dq6FUc2mUV2vobcgci2OSaj9AqH+3XMyOysO4EHysmEzhNo612pmBXZb4D8yJk2uMaveVcbHmnit6s1EETRhwzn" +
        "iFFAqyOjgwT119G1kqJsKnNp2ojk19zVkdzhv7ZJfb+dweVSrx1SnlzkCVrKPUe4hUx5GTU5efIRRh/u/yctiYm9qZ69wUaUaAUJ" +
        "MkGgeyz+w3AOvGK+ycmodKzXD0hK562Qxwsgny8UOEmBbvtNywxYwTxdKHt3fg+xQ7z+0C/7Gn1U1Qrbsxx87z1BRI9m82D61U7M" +
        "jVto8UqQtA4d4iXVlgzNYxTPLA0VTb0goBKwf22RyagO1MVxLabUKXGurlwnUef9gRo5riDxWVJp5jxowv3eLvH8iWXsbk9YoOHD" +
        "W1ySOC0gDy36TgeTn8yU8fJDNBtsTY6g0jK+fVv/+DAPd6mh5GOo6Qd6XBC5YP3i9NNOr2NEOWYX4lLzXQNtqDB5nisOono+Wsc3" +
        "6v+JtMtXXnSCluBpBQZqOHG7k+sdY6y5m/B2y0Wqj2os2ddUt5PTZX0r7x8P5ozVuEkG4Kw3x3BHOjeNU22BeCiaxymkSLdgYKUk" +
        "VPILtuo5XWT3954JdntN6hczbMhqSS7MJw5A0JHaCSif60+6jKwntWBWRdJmu6PmWEYVoRCWdJqXaF3po9e+qvZumhv5yXLX9X4o" +
        "BvxmceHF8NEICMzv3dXsB+GPHt4qgaVwqecYcHxNIaLbGl7vTRB4MonQvoHIj0BjkFnvoEduu080hFGET8l2Q/INAoDm68IkJGPl" +
        "ZKSWNo5hojw/YWhN65bPFruN8fDkdLwQynPsSM2jakG2Z6Unu0ZtwMQtpEHQrzn0S0eKAWI5yzm7Cys5+y4UPu+/3sjq1fxReG7P" +
        "o9UmE2s2Q+el5hSvOTMc7ucTtlyp+a1XKZshoeM+bpin8eVZ0GqiXFedQjK6a9OVUHzmBZCkCu5HtJ9f83IevwLnZkPlSt0KNNt7" +
        "Be/bq1/lo0O11yYHcOgj4I/tjFhL94XbpjFr9sqrKSsj67f0JXIusKgT3LDeZoPrfVTKaQdY4oe8lhN6dEdVnA/IkMyCccAtS2vH" +
        "JwRrfRmKURQp8jdQOmsdQUITbQmjF7Fz5viPUILAfzIkuGRfjf2+H7zRnoGEZxtCkBUQzhaXTzL7en6P+dy0ATOC6lbBG7aRDWMU" +
        "BG2pQ0vtdv30uVH1VcXQhqq91BpWvrnPD+b4qH+loGsPHCSopVPMMVahfUwTSGbmyqWgiq1VN08aWPwfqos7Krf1POEql8jkas8f" +
        "gorD5Yp6uVovUqpYtGYnEnwtJRRDOP4r2JIvFz3ploICZVS/UeK0YyaKQxmeVNJbh1Tmre4K3XoAAACUIEt7r+oGKfcDKRyFw7lE" +
        "BmfPxABChskgZ1GcYIxH18FpQBYG+r2lQkNE8WTI4t2UgB4x6ZlhIJEAAAA="

    @Volatile
    private var cached: Bitmap? = null
    @Volatile
    private var tried: Boolean = false

    /** Decodes the avatar once and caches it; null when the bytes are unusable. */
    fun loadAvatarBitmap(): Bitmap? {
        cached?.let { return it }
        if (tried) return null
        tried = true
        val bytes = runCatching { Base64.decode(base64Webp, Base64.DEFAULT) }.getOrNull()
            ?: return null
        val bitmap = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
            ?: return null
        cached = bitmap
        return bitmap
    }
}
