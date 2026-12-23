import groovy.json.JsonOutput
import org.gradle.api.GradleException
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.*

import javax.imageio.ImageIO
import java.awt.image.BufferedImage

/**
 * Puts every emoji picture on one sheet and writes a bitmap font for it: the emoji on line n of emoji.tsv is the
 * private-use letter U+E000 + n. Each 32x32 picture gets a cell 36 tall with 2 empty rows above it, so at height 9 it
 * draws 8x8 and sits half a pixel lower than a letter's top, level with the text around it.
 */
@CacheableTask
abstract class EmojiFontTask extends DefaultTask {
    static final int SIZE = 32, CELL_HEIGHT = 36, TOP = 2, COLUMNS = 32, FIRST = 0xE000

    @InputFile @PathSensitive(PathSensitivity.NONE) abstract RegularFileProperty getTable()
    @InputDirectory @PathSensitive(PathSensitivity.RELATIVE) abstract DirectoryProperty getSprites()
    @OutputDirectory abstract DirectoryProperty getOutput()

    @TaskAction
    void make() {
        System.setProperty('java.awt.headless', 'true')
        // The same lines EmojiIndex.parse keeps, in the same order.
        List<String> names = table.get().asFile.readLines('UTF-8')
                .findAll { !it.isBlank() && !it.startsWith('#') }
                .collect { it.split('\t', -1) }
                .findAll { it.length >= 5 && !it[0].isEmpty() && !it[2].isEmpty() && it[3].isInteger() }
                .collect { it[0] }
        if (names.isEmpty() || names.size() > 6400) throw new GradleException("${names.size()} emoji don't fit the private-use letters")
        int rows = (names.size() + COLUMNS - 1).intdiv(COLUMNS)
        def sheet = new BufferedImage(COLUMNS * SIZE, rows * CELL_HEIGHT, BufferedImage.TYPE_INT_ARGB)
        names.eachWithIndex { String name, int i ->
            File f = sprites.file(name + '.png').get().asFile
            BufferedImage img = ImageIO.read(f)
            if (img == null || img.width != SIZE || img.height != SIZE) throw new GradleException("${f} isn't a ${SIZE}x${SIZE} picture")
            int x = (i % COLUMNS) * SIZE, y = i.intdiv(COLUMNS) * CELL_HEIGHT + TOP
            for (int py = 0; py < SIZE; py++) for (int px = 0; px < SIZE; px++) sheet.setRGB(x + px, y + py, img.getRGB(px, py))
            // A font letter is as wide as its last column that isn't empty. This nearly invisible dot
            // in the empty row above gives every emoji the same width.
            sheet.setRGB(x + SIZE - 1, y - 1, 0x01FFFFFF)
        }
        File assets = output.dir('assets/speakeasy').get().asFile
        File png = new File(assets, 'textures/font/emoji.png'), json = new File(assets, 'font/emoji.json')
        png.parentFile.mkdirs()
        json.parentFile.mkdirs()
        ImageIO.write(sheet, 'png', png)
        List<String> chars = (0..<rows).collect { int row ->
            (0..<COLUMNS).collect { int col ->
                int i = row * COLUMNS + col
                String.valueOf((char) (i < names.size() ? FIRST + i : 0))
            }.join('')
        }
        json.setText(JsonOutput.toJson([providers: [[type: 'bitmap', file: 'speakeasy:font/emoji.png', height: 9, ascent: 8, chars: chars]]]), 'UTF-8')
    }
}
