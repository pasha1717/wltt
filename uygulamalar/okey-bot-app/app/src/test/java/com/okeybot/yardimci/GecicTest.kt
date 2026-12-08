package com.okeybot.yardimci
import java.io.File
import org.junit.Test
class GecicTest {
    @Test fun a() {
        val ps = Vision.sablonlariOku(File("src/main/assets/puan_sablon.txt").readText())
        val im = Class.forName("javax.imageio.ImageIO").getMethod("read", File::class.java).invoke(null, File("/root/.claude/uploads/28373a56-d3f1-59c7-a84c-c32cfe70e6b6/cb37c5ac-image.jpg"))
        val bi = Class.forName("java.awt.image.BufferedImage")
        val w = bi.getMethod("getWidth").invoke(im) as Int; val h = bi.getMethod("getHeight").invoke(im) as Int
        val px = IntArray(w*h); val i = Int::class.javaPrimitiveType
        bi.getMethod("getRGB", i,i,i,i, IntArray::class.java, i,i).invoke(im,0,0,w,h,px,0,w)
        val f = Frame(w,h,px)
        val dx = Vision.pencereKaymasi(f)
        println("SONUC dx=$dx deste=" + Vision.sayiOku(f, 882, 626, 913, 648, ps) + " puan=" + Vision.puanOku(f, ps, dx ?: 0.0) + " size=${w}x$h")
    }
}
