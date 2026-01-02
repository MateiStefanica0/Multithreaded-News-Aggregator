build:
	javac -cp ".:jackson-core-2.17.0.jar:jackson-databind-2.17.0.jar:jackson-annotations-2.17.0.jar" \
	Article.java JsonReader.java Tema1.java Worker.java

run:
	java -cp ".:jackson-core-2.17.0.jar:jackson-databind-2.17.0.jar:jackson-annotations-2.17.0.jar" \
	Tema1 $(ARGS)

clean:
	rm -f Article.class JsonReader.class Tema1.class Worker.class
