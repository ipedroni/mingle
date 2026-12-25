"""Android entry point for KCC's image-directory to EPUB conversion."""
from pathlib import Path


def convert(images_dir, output_dir, title):
    from kindlecomicconverter import comic2ebook

    result = comic2ebook.main([
        "--format", "EPUB", "--profile", "K11", "--manga-style", "--tempdir",
        "--title", title, "--output", output_dir, images_dir,
    ])
    files = list(Path(output_dir).glob("*.epub"))
    if result != 0 or len(files) != 1 or not files[0].stat().st_size:
        raise RuntimeError("O KCC não gerou um EPUB único.")
    return str(files[0])
